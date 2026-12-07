package xyz.digitalbank.demo.ui.home

import android.app.Application
import android.os.SystemClock
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import xyz.digitalbank.demo.data.BankRepository
import xyz.digitalbank.demo.data.model.MeSummary
import xyz.digitalbank.demo.ui.common.ApiResult
import xyz.digitalbank.demo.ui.common.MoneyFormat
import xyz.digitalbank.demo.ui.common.UiState
import xyz.digitalbank.demo.ui.common.refresh

class HomeViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = BankRepository(application)
    private val _state = MutableStateFlow<UiState<MeSummary>>(UiState.Loading)
    val state: StateFlow<UiState<MeSummary>> = _state.asStateFlow()

    /** One-shot messages (refresh failed while content is shown). */
    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 1)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    /** Unread notification count from a fresh me/summary (not re-emitted on re-render). */
    private val _unreadNotifications = MutableSharedFlow<Int>(extraBufferCapacity = 1)
    val unreadNotifications: SharedFlow<Int> = _unreadNotifications.asSharedFlow()

    private var loadJob: Job? = null
    private var loadedAt = 0L

    init {
        load()
    }

    fun load() {
        loadJob?.cancel()
        val previous = _state.value.dataOrNull
        _state.value = if (previous != null) UiState.Content(previous, refreshing = true) else UiState.Loading
        loadJob = viewModelScope.launch {
            MoneyFormat.refresh(repository)
            when (val result = repository.meSummary()) {
                is ApiResult.Success -> {
                    result.data.displayCurrency?.let { MoneyFormat.select(it) }
                    loadedAt = SystemClock.elapsedRealtime()
                    _state.value = UiState.Content(result.data)
                    result.data.unreadNotifications?.let { _unreadNotifications.tryEmit(it) }
                }
                is ApiResult.Error -> if (previous != null) {
                    _state.value = UiState.Content(previous)
                    if (!result.isSessionExpired) _messages.tryEmit(result.message)
                } else {
                    _state.value = UiState.Error(result.message)
                }
            }
        }
    }

    /** Reloads when the data is older than [maxAgeMs] (e.g. coming back from a payment). */
    fun refreshIfStale(maxAgeMs: Long = 30_000L) {
        if (loadJob?.isActive == true) return
        if (loadedAt > 0 && SystemClock.elapsedRealtime() - loadedAt > maxAgeMs) load()
    }
}
