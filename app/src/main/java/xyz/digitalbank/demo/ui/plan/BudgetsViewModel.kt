package xyz.digitalbank.demo.ui.plan

import android.app.Application
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import xyz.digitalbank.demo.R
import xyz.digitalbank.demo.data.model.Budget
import xyz.digitalbank.demo.data.model.BudgetCategory
import xyz.digitalbank.demo.data.model.Insights
import xyz.digitalbank.demo.ui.common.ApiResult
import xyz.digitalbank.demo.ui.common.UiState
import java.math.BigDecimal

class BudgetsViewModel(application: Application) : PlanViewModel(application) {

    private val _state = MutableStateFlow<UiState<Insights>>(UiState.Loading)
    val state: StateFlow<UiState<Insights>> = _state.asStateFlow()

    /** Selectable months, newest first ("2026-12"). */
    private val _months = MutableStateFlow<List<String>>(emptyList())
    val months: StateFlow<List<String>> = _months.asStateFlow()

    private val _selectedMonth = MutableStateFlow<String?>(null)
    val selectedMonth: StateFlow<String?> = _selectedMonth.asStateFlow()

    private val _categories = MutableStateFlow<List<BudgetCategory>>(emptyList())
    val categories: StateFlow<List<BudgetCategory>> = _categories.asStateFlow()

    private var loadJob: Job? = null

    init {
        load()
    }

    val budgets: List<Budget> get() = _state.value.dataOrNull?.budgets.orEmpty()

    fun selectMonth(month: String) {
        if (month == _selectedMonth.value) return
        _selectedMonth.value = month
        load(keepContent = false)
    }

    fun load() = load(keepContent = true)

    private fun load(keepContent: Boolean) {
        loadJob?.cancel()
        val previous = if (keepContent) _state.value.dataOrNull else null
        _state.value = if (previous != null) UiState.Content(previous, refreshing = true) else UiState.Loading
        loadJob = viewModelScope.launch {
            val insights = async { repository.insights(_selectedMonth.value) }
            val months = if (_months.value.isEmpty()) async { repository.insightMonths() } else null
            val categories = if (_categories.value.isEmpty()) async { repository.budgetCategories() } else null
            months?.await()?.onSuccess { _months.value = it }
            categories?.await()?.onSuccess { _categories.value = it }
            when (val result = insights.await()) {
                is ApiResult.Success -> {
                    if (_selectedMonth.value == null) _selectedMonth.value = result.data.month ?: _months.value.firstOrNull()
                    _state.value = UiState.Content(result.data)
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

    fun ensureCategories() {
        if (_categories.value.isNotEmpty()) return
        viewModelScope.launch {
            repository.budgetCategories()
                .onSuccess { _categories.value = it }
                .onError { if (!it.isSessionExpired) emit(PlanEvent.Message(it.message)) }
        }
    }

    fun saveBudget(categoryCode: String, categoryName: String, monthlyLimitUsd: BigDecimal) {
        submit({ repository.setBudget(categoryCode, monthlyLimitUsd) }, reload = ::load) {
            PlanEvent.FormDone(string(R.string.budgets_saved, categoryName))
        }
    }

    fun deleteBudget(budget: Budget) {
        val id = budget.id ?: return
        submit({ repository.deleteBudget(id) }, inForm = false, reload = ::load) {
            PlanEvent.Message(string(R.string.budgets_deleted, budget.categoryName.orEmpty()))
        }
    }
}
