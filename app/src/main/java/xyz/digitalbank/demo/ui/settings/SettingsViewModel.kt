package xyz.digitalbank.demo.ui.settings

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import xyz.digitalbank.demo.data.BankRepository
import xyz.digitalbank.demo.ui.common.ApiResult
import xyz.digitalbank.demo.ui.common.DisplayCurrency
import xyz.digitalbank.demo.ui.common.MoneyFormat
import xyz.digitalbank.demo.ui.common.UiState
import xyz.digitalbank.demo.ui.common.refresh
import xyz.digitalbank.demo.ui.common.saveSelection

class SettingsViewModel(application: Application) : AndroidViewModel(application) {

    sealed class Event {
        data class Message(val text: String) : Event()
        object CurrencySaved : Event()
        object DataCreated : Event()
        object DataDeleted : Event()
    }

    private val repository = BankRepository(application)

    private val _currencies = MutableStateFlow<UiState<List<DisplayCurrency>>>(UiState.Loading)
    val currencies: StateFlow<UiState<List<DisplayCurrency>>> = _currencies.asStateFlow()

    /** True while a currency change or demo-data request is running. */
    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    private val _events = MutableSharedFlow<Event>(extraBufferCapacity = 2)
    val events: SharedFlow<Event> = _events.asSharedFlow()

    init {
        loadCurrencies()
    }

    fun loadCurrencies() {
        _currencies.value = UiState.Loading
        viewModelScope.launch {
            val loaded = MoneyFormat.refresh(repository, force = true)
            _currencies.value = if (loaded || MoneyFormat.isLoaded) {
                UiState.Content(MoneyFormat.available)
            } else {
                UiState.Error("Unable to load currencies. Please try again.")
            }
        }
    }

    fun selectCurrency(code: String) {
        if (_busy.value || code == MoneyFormat.current.code) return
        _busy.value = true
        viewModelScope.launch {
            MoneyFormat.saveSelection(repository, code)
                .onSuccess { _events.tryEmit(Event.CurrencySaved) }
                .onError { report(it) }
            _busy.value = false
        }
    }

    fun createDemoData() = runDataAction(Event.DataCreated) { repository.createDemoData() }

    fun deleteMyData() = runDataAction(Event.DataDeleted) { repository.deleteMyData() }

    private fun runDataAction(success: Event, call: suspend () -> ApiResult<Unit>) {
        if (_busy.value) return
        _busy.value = true
        viewModelScope.launch {
            call().onSuccess { _events.tryEmit(success) }.onError { report(it) }
            _busy.value = false
        }
    }

    private fun report(error: ApiResult.Error) {
        if (!error.isSessionExpired) _events.tryEmit(Event.Message(error.message))
    }
}
