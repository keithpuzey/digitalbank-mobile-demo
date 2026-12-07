package xyz.digitalbank.demo.ui.more

import android.app.Application
import androidx.annotation.StringRes
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import xyz.digitalbank.demo.R
import xyz.digitalbank.demo.data.BankRepository
import xyz.digitalbank.demo.data.model.Card
import xyz.digitalbank.demo.data.model.CardControlsRequest
import xyz.digitalbank.demo.data.model.CardLimitsRequest
import xyz.digitalbank.demo.ui.common.ApiResult
import xyz.digitalbank.demo.ui.common.UiState
import java.math.BigDecimal

/** One card usage switch (maps to a field of PUT cards/{id}/controls). */
enum class CardControl(@StringRes val label: Int) {
    ONLINE(R.string.cards_switch_online),
    INTERNATIONAL(R.string.cards_switch_international),
    ATM(R.string.cards_switch_atm),
    CONTACTLESS(R.string.cards_switch_contactless);

    fun valueOf(card: Card): Boolean = when (this) {
        ONLINE -> card.onlineEnabled
        INTERNATIONAL -> card.internationalEnabled
        ATM -> card.atmEnabled
        CONTACTLESS -> card.contactlessEnabled
    } == true

    fun applyTo(card: Card, enabled: Boolean): Card = when (this) {
        ONLINE -> card.copy(onlineEnabled = enabled)
        INTERNATIONAL -> card.copy(internationalEnabled = enabled)
        ATM -> card.copy(atmEnabled = enabled)
        CONTACTLESS -> card.copy(contactlessEnabled = enabled)
    }

    /** Request body with only this switch set (others omitted = unchanged). */
    fun request(enabled: Boolean): CardControlsRequest = when (this) {
        ONLINE -> CardControlsRequest(online = enabled)
        INTERNATIONAL -> CardControlsRequest(international = enabled)
        ATM -> CardControlsRequest(atm = enabled)
        CONTACTLESS -> CardControlsRequest(contactless = enabled)
    }
}

sealed class CardsEvent {
    data class Message(val text: String) : CardsEvent()
    data class MessageRes(@StringRes val resId: Int, val args: List<String> = emptyList()) : CardsEvent()
    data class Replaced(val newCard: Card) : CardsEvent()
    data class ControlSaved(val control: CardControl, val enabled: Boolean) : CardsEvent()
}

class CardsViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = BankRepository(application)

    private val _state = MutableStateFlow<UiState<List<Card>>>(UiState.Loading)
    val state: StateFlow<UiState<List<Card>>> = _state.asStateFlow()

    /** Ids of cards with a request in flight (their buttons/switches are disabled). */
    private val _busy = MutableStateFlow<Set<Long>>(emptySet())
    val busy: StateFlow<Set<Long>> = _busy.asStateFlow()

    private val _events = MutableSharedFlow<CardsEvent>(extraBufferCapacity = 4)
    val events: SharedFlow<CardsEvent> = _events.asSharedFlow()

    private var loadJob: Job? = null

    init {
        load()
    }

    private val cards: List<Card> get() = _state.value.dataOrNull.orEmpty()

    fun load() {
        loadJob?.cancel()
        val previous = _state.value.dataOrNull
        _state.value = if (previous != null) UiState.Content(previous, refreshing = true) else UiState.Loading
        loadJob = viewModelScope.launch {
            when (val result = repository.cards()) {
                is ApiResult.Success -> publish(result.data)
                is ApiResult.Error -> if (previous != null) {
                    publish(previous)
                    report(result)
                } else {
                    _state.value = UiState.Error(result.message)
                }
            }
        }
    }

    fun toggleFreeze(cardId: Long) {
        val card = cards.firstOrNull { it.id == cardId } ?: return
        if (!CardRules.isLive(card.status)) return
        val freeze = !CardRules.isFrozen(card.status)
        runForCard(cardId) {
            val result = if (freeze) repository.freezeCard(cardId) else repository.unfreezeCard(cardId)
            when (result) {
                is ApiResult.Success -> {
                    replace(result.data)
                    val lastFour = result.data.lastFour ?: card.lastFour.orEmpty()
                    emit(CardsEvent.MessageRes(if (freeze) R.string.cards_frozen_message else R.string.cards_unfrozen_message, listOf(lastFour)))
                }
                is ApiResult.Error -> if (result.httpCode == 409) {
                    // State conflict (already frozen/active, e.g. changed on the web): explain and resync.
                    emit(CardsEvent.MessageRes(R.string.cards_conflict_message, listOf(result.message)))
                    load()
                } else {
                    report(result)
                }
            }
        }
    }

    /** Optimistically updates the switch; reverts it and reports the error if the request fails. */
    fun setControl(cardId: Long, control: CardControl, enabled: Boolean) {
        if (cardId in _busy.value) return
        val card = cards.firstOrNull { it.id == cardId } ?: return
        val before = control.valueOf(card)
        if (before == enabled) return
        replace(control.applyTo(card, enabled))
        runForCard(cardId) {
            when (val result = repository.setCardControls(cardId, control.request(enabled))) {
                is ApiResult.Success -> {
                    replace(result.data)
                    emit(CardsEvent.ControlSaved(control, enabled))
                }
                is ApiResult.Error -> {
                    cards.firstOrNull { it.id == cardId }?.let { replace(control.applyTo(it, before)) }
                    report(result)
                }
            }
        }
    }

    fun saveLimits(cardId: Long, dailySpendLimitUsd: BigDecimal, dailyAtmLimitUsd: BigDecimal) {
        runForCard(cardId) {
            when (val result = repository.setCardLimits(cardId, CardLimitsRequest(dailySpendLimitUsd, dailyAtmLimitUsd))) {
                is ApiResult.Success -> {
                    replace(result.data)
                    emit(CardsEvent.MessageRes(R.string.cards_limits_saved))
                }
                is ApiResult.Error -> report(result)
            }
        }
    }

    /** Report lost/stolen: the card is cancelled and a new one issued; the list is reloaded. */
    fun reportLost(cardId: Long) {
        runForCard(cardId) {
            when (val result = repository.replaceCard(cardId)) {
                is ApiResult.Success -> {
                    emit(CardsEvent.Replaced(result.data))
                    reloadNow()
                }
                is ApiResult.Error -> report(result)
            }
        }
    }

    private suspend fun reloadNow() {
        repository.cards().onSuccess { publish(it) }.onError { report(it) }
    }

    private fun runForCard(cardId: Long, block: suspend () -> Unit) {
        if (cardId in _busy.value) return
        _busy.update { it + cardId }
        viewModelScope.launch {
            try {
                block()
            } finally {
                _busy.update { it - cardId }
            }
        }
    }

    private fun replace(card: Card) {
        val id = card.id ?: return
        val list = cards
        if (list.none { it.id == id }) return
        publish(list.map { if (it.id == id) card else it })
    }

    private fun publish(list: List<Card>) {
        _state.value = if (list.isEmpty()) UiState.Empty else UiState.Content(list)
    }

    private fun emit(event: CardsEvent) {
        _events.tryEmit(event)
    }

    private fun report(error: ApiResult.Error) {
        if (!error.isSessionExpired) emit(CardsEvent.Message(error.message))
    }
}
