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
import xyz.digitalbank.demo.data.model.Account
import xyz.digitalbank.demo.data.model.Goal
import xyz.digitalbank.demo.data.model.GoalMoveRequest
import xyz.digitalbank.demo.data.model.GoalRequest
import xyz.digitalbank.demo.ui.common.ApiResult
import xyz.digitalbank.demo.ui.common.MoneyFormat
import xyz.digitalbank.demo.ui.common.UiState
import java.math.BigDecimal

/** Goals plus the KPI totals shown above the list. */
data class GoalsData(
    val goals: List<Goal>,
    val totalSaved: BigDecimal,
    val totalTarget: BigDecimal,
    val activeCount: Int,
    val completedCount: Int,
) {
    companion object {
        fun of(goals: List<Goal>): GoalsData {
            val completed = goals.count { PlanRules.goalStatus(it) == GoalStatus.COMPLETED }
            return GoalsData(
                goals = goals,
                totalSaved = goals.fold(BigDecimal.ZERO) { sum, g -> sum + (g.savedAmount ?: BigDecimal.ZERO) },
                totalTarget = goals.fold(BigDecimal.ZERO) { sum, g -> sum + (g.targetAmount ?: BigDecimal.ZERO) },
                activeCount = goals.size - completed,
                completedCount = completed,
            )
        }
    }
}

class GoalsViewModel(application: Application) : PlanViewModel(application) {

    private val _state = MutableStateFlow<UiState<GoalsData>>(UiState.Loading)
    val state: StateFlow<UiState<GoalsData>> = _state.asStateFlow()

    private val _accounts = MutableStateFlow<List<Account>>(emptyList())
    val accounts: StateFlow<List<Account>> = _accounts.asStateFlow()

    /** Icon name → category label (GET api/v1/goals/icons), in backend order. */
    private val _icons = MutableStateFlow<Map<String, String>>(emptyMap())
    val icons: StateFlow<Map<String, String>> = _icons.asStateFlow()

    private var loadJob: Job? = null

    init {
        load()
    }

    val savingsAccounts: List<Account> get() = PlanRules.accountsOf(_accounts.value, "SAV")
    val checkingAccounts: List<Account> get() = PlanRules.accountsOf(_accounts.value, "CHK")

    fun load() {
        loadJob?.cancel()
        val previous = _state.value.dataOrNull
        _state.value = if (previous != null) UiState.Content(previous, refreshing = true) else UiState.Loading
        loadJob = viewModelScope.launch {
            val goals = async { repository.goals() }
            val summary = async { repository.meSummary() }
            val icons = if (_icons.value.isEmpty()) async { repository.goalIcons() } else null
            summary.await().onSuccess { _accounts.value = it.accounts.orEmpty() }
            icons?.await()?.onSuccess { _icons.value = it }
            when (val result = goals.await()) {
                is ApiResult.Success -> {
                    val sorted = result.data.sortedBy { PlanRules.goalStatus(it) == GoalStatus.COMPLETED }
                    _state.value = if (sorted.isEmpty()) UiState.Empty else UiState.Content(GoalsData.of(sorted))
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

    /** Loads icons/accounts for the forms if the first load couldn't. */
    fun ensureFormData() {
        if (_icons.value.isNotEmpty() && _accounts.value.isNotEmpty()) return
        viewModelScope.launch {
            if (_icons.value.isEmpty()) {
                repository.goalIcons().onSuccess { _icons.value = it }.onError { report(it) }
            }
            if (_accounts.value.isEmpty()) {
                repository.meSummary().onSuccess { _accounts.value = it.accounts.orEmpty() }.onError { report(it) }
            }
        }
    }

    fun createGoal(name: String, icon: String, targetUsd: BigDecimal, targetDate: String?, savingsAccountId: Long) {
        val request = GoalRequest(name.trim(), icon, targetUsd, targetDate?.takeIf { it.isNotBlank() }, savingsAccountId)
        submit({ repository.createGoal(request) }, reload = ::load) { goal ->
            PlanEvent.FormDone(string(R.string.goals_created, goal.name ?: request.name))
        }
    }

    fun contribute(goal: Goal, checkingAccountId: Long, amountUsd: BigDecimal, idempotencyKey: String) {
        val id = goal.id ?: return
        submit({ repository.contributeToGoal(id, GoalMoveRequest(checkingAccountId, amountUsd), idempotencyKey) }, reload = ::load) { result ->
            if (result.justCompleted == true) {
                PlanEvent.GoalReached(result.goal ?: goal)
            } else {
                PlanEvent.FormDone(string(R.string.goals_contributed, MoneyFormat.format(amountUsd), goal.name.orEmpty()))
            }
        }
    }

    fun withdraw(goal: Goal, checkingAccountId: Long, amountUsd: BigDecimal, idempotencyKey: String) {
        val id = goal.id ?: return
        submit({ repository.withdrawFromGoal(id, GoalMoveRequest(checkingAccountId, amountUsd), idempotencyKey) }, reload = ::load) {
            PlanEvent.FormDone(string(R.string.goals_withdrawn, MoneyFormat.format(amountUsd), goal.name.orEmpty()))
        }
    }

    fun delete(goal: Goal) {
        val id = goal.id ?: return
        submit({ repository.deleteGoal(id) }, inForm = false, reload = ::load) {
            PlanEvent.Message(string(R.string.goals_deleted, goal.name.orEmpty()))
        }
    }

    private fun report(error: ApiResult.Error) {
        if (!error.isSessionExpired) emit(PlanEvent.Message(error.message))
    }
}
