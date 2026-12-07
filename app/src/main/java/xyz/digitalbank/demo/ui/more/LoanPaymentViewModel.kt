package xyz.digitalbank.demo.ui.more

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import xyz.digitalbank.demo.data.BankRepository
import xyz.digitalbank.demo.data.model.Account
import xyz.digitalbank.demo.data.model.LoanAccount
import xyz.digitalbank.demo.data.model.LoanApplication
import xyz.digitalbank.demo.data.model.LoanPaymentRequest
import xyz.digitalbank.demo.data.model.LoanPaymentResult
import xyz.digitalbank.demo.ui.common.ApiResult
import xyz.digitalbank.demo.ui.common.UiState
import java.math.BigDecimal
import java.util.Locale

data class LoanPaymentData(val loan: LoanAccount, val checkingAccounts: List<Account>)

/**
 * One Idempotency-Key per payment attempt: the same key is reused when the user retries the identical request,
 * and a new key is created when the request changes (or after a successful payment).
 */
class IdempotencyKeys(private val newKey: () -> String = { BankRepository.newIdempotencyKey() }) {
    private var request: Any? = null
    private var key: String? = null

    fun keyFor(request: Any): String {
        if (request != this.request || key == null) {
            this.request = request
            key = newKey()
        }
        return key!!
    }

    fun reset() {
        request = null
        key = null
    }
}

class LoanPaymentViewModel(application: Application, savedState: SavedStateHandle) : AndroidViewModel(application) {

    private val repository = BankRepository(application)
    private val loanId: Long? = longArg(savedState.get<Any>(LoanPaymentFragment.ARG_LOAN_ID))
    private val keys = IdempotencyKeys()

    private val _state = MutableStateFlow<UiState<LoanPaymentData>>(UiState.Loading)
    val state: StateFlow<UiState<LoanPaymentData>> = _state.asStateFlow()

    val option = MutableStateFlow<LoanRules.PaymentOption?>(null)
    var fromAccountId: Long? = null

    private val _submitting = MutableStateFlow(false)
    val submitting: StateFlow<Boolean> = _submitting.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    private val _result = MutableStateFlow<LoanPaymentResult?>(null)
    val result: StateFlow<LoanPaymentResult?> = _result.asStateFlow()

    private var loadJob: Job? = null

    init {
        load()
    }

    fun load() {
        loadJob?.cancel()
        val previous = _state.value.dataOrNull
        _state.value = if (previous != null) UiState.Content(previous, refreshing = true) else UiState.Loading
        loadJob = viewModelScope.launch {
            val loansCall = async { repository.loans() }
            val summaryCall = async { repository.meSummary() }
            val loans = loansCall.await()
            val summary = summaryCall.await()
            val error = (loans as? ApiResult.Error) ?: (summary as? ApiResult.Error)
            if (error != null) {
                _state.value = if (previous != null) UiState.Content(previous) else UiState.Error(error.message)
                if (previous != null && !error.isSessionExpired) _error.value = error.message
                return@launch
            }
            val loan = loans.getOrNull().orEmpty().firstOrNull { it.id == loanId }
            if (loan == null) {
                _state.value = UiState.Empty
                return@launch
            }
            val accounts = summary.getOrNull()?.accounts.orEmpty()
                .filter { it.category?.uppercase(Locale.ROOT) == "CHK" && it.id != null }
            if (fromAccountId == null || accounts.none { it.id == fromAccountId }) {
                fromAccountId = accounts.maxByOrNull { it.balance ?: BigDecimal.ZERO }?.id
            }
            _state.value = UiState.Content(LoanPaymentData(loan, accounts))
        }
    }

    /** Call after validating with [LoanRules.checkPayment]; [otherUsd] is used for [LoanRules.PaymentOption.OTHER]. */
    fun pay(fromAccountId: Long, option: LoanRules.PaymentOption, otherUsd: BigDecimal?) {
        val id = loanId ?: return
        if (_submitting.value) return
        val request = when (option) {
            LoanRules.PaymentOption.MONTHLY -> LoanPaymentRequest(fromAccountId, preset = LoanRules.PRESET_MONTHLY)
            LoanRules.PaymentOption.PAYOFF -> LoanPaymentRequest(fromAccountId, preset = LoanRules.PRESET_PAYOFF)
            LoanRules.PaymentOption.OTHER -> LoanPaymentRequest(fromAccountId, amount = otherUsd ?: return)
        }
        _submitting.value = true
        _error.value = null
        viewModelScope.launch {
            when (val result = repository.payLoan(id, request, keys.keyFor(request))) {
                is ApiResult.Success -> {
                    keys.reset()
                    _result.value = result.data
                    val data = _state.value.dataOrNull
                    val loan = result.data.loan
                    if (data != null && loan != null) _state.value = UiState.Content(data.copy(loan = loan))
                }
                is ApiResult.Error -> if (!result.isSessionExpired) _error.value = result.message
            }
            _submitting.value = false
        }
    }

    fun clearError() {
        _error.value = null
    }
}

class LoanApplicationDetailViewModel(application: Application, savedState: SavedStateHandle) : AndroidViewModel(application) {

    private val repository = BankRepository(application)
    private val applicationId: Long? =
        longArg(savedState.get<Any>(LoanApplicationDetailFragment.ARG_APPLICATION_ID))

    private val _state = MutableStateFlow<UiState<LoanApplication>>(UiState.Loading)
    val state: StateFlow<UiState<LoanApplication>> = _state.asStateFlow()

    private var loadJob: Job? = null

    init {
        load()
    }

    fun load() {
        val id = applicationId ?: run {
            _state.value = UiState.Empty
            return
        }
        loadJob?.cancel()
        val previous = _state.value.dataOrNull
        _state.value = if (previous != null) UiState.Content(previous, refreshing = true) else UiState.Loading
        loadJob = viewModelScope.launch {
            _state.value = when (val result = repository.loanApplication(id)) {
                is ApiResult.Success -> UiState.Content(result.data)
                is ApiResult.Error -> previous?.let { UiState.Content(it) } ?: UiState.Error(result.message)
            }
        }
    }
}
