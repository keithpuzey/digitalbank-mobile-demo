package xyz.digitalbank.demo.ui.plan

import android.app.Application
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import xyz.digitalbank.demo.data.model.RecurringSummary
import xyz.digitalbank.demo.ui.common.ApiResult
import xyz.digitalbank.demo.ui.common.UiState

class RecurringViewModel(application: Application) : PlanViewModel(application) {

    private val _state = MutableStateFlow<UiState<RecurringSummary>>(UiState.Loading)
    val state: StateFlow<UiState<RecurringSummary>> = _state.asStateFlow()

    private var loadJob: Job? = null

    init {
        load()
    }

    fun load() {
        loadJob?.cancel()
        val previous = _state.value.dataOrNull
        _state.value = if (previous != null) UiState.Content(previous, refreshing = true) else UiState.Loading
        loadJob = viewModelScope.launch {
            when (val result = repository.recurring()) {
                is ApiResult.Success -> {
                    // Active first (price increases on top), then stopped; each by annual cost.
                    val charges = result.data.charges.orEmpty().sortedWith(
                        compareBy<xyz.digitalbank.demo.data.model.RecurringCharge> { PlanRules.recurringStatus(it).ordinal }
                            .thenByDescending { it.annualCost },
                    )
                    _state.value = if (charges.isEmpty()) UiState.Empty else UiState.Content(result.data.copy(charges = charges))
                }
                is ApiResult.Error -> if (previous != null) {
                    _state.value = UiState.Content(previous)
                    if (!result.isSessionExpired) emit(PlanEvent.Message(result.message))
                } else {
                    _state.value = UiState.Error(result.message)
                }
            }
        }
    }
}
