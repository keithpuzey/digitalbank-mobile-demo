package xyz.digitalbank.demo.ui.more

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import xyz.digitalbank.demo.data.BankRepository
import xyz.digitalbank.demo.data.model.Account
import xyz.digitalbank.demo.data.model.LoanAccount
import xyz.digitalbank.demo.data.model.LoanApplication
import xyz.digitalbank.demo.data.model.LoanApplicationRequest
import xyz.digitalbank.demo.data.model.LoanProduct
import xyz.digitalbank.demo.data.model.LoanQuote
import xyz.digitalbank.demo.data.model.LoanQuoteRequest
import xyz.digitalbank.demo.ui.common.ApiResult
import xyz.digitalbank.demo.ui.common.UiState
import java.math.BigDecimal
import java.util.Locale

/** What the Apply tab needs: products, employment statuses (code → label) and checking accounts for the deposit. */
data class LoanApplyData(
    val products: List<LoanProduct>,
    val employmentStatuses: Map<String, String>,
    val checkingAccounts: List<Account>,
)

sealed class QuoteState {
    /** No valid input yet. */
    object Idle : QuoteState()
    object Loading : QuoteState()
    data class Ready(val quote: LoanQuote) : QuoteState()
    data class Error(val message: String) : QuoteState()
}

class LoansViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = BankRepository(application)

    val tab = MutableStateFlow(TAB_MY)

    private val _loans = MutableStateFlow<UiState<List<LoanAccount>>>(UiState.Loading)
    val loans: StateFlow<UiState<List<LoanAccount>>> = _loans.asStateFlow()

    private val _applications = MutableStateFlow<UiState<List<LoanApplication>>>(UiState.Loading)
    val applications: StateFlow<UiState<List<LoanApplication>>> = _applications.asStateFlow()

    private val _applyData = MutableStateFlow<UiState<LoanApplyData>>(UiState.Loading)
    val applyData: StateFlow<UiState<LoanApplyData>> = _applyData.asStateFlow()

    // Apply form selections that aren't plain text fields (text fields keep their own state).
    private val _productCode = MutableStateFlow<String?>(null)
    val productCode: StateFlow<String?> = _productCode.asStateFlow()

    private val _term = MutableStateFlow<Int?>(null)
    val term: StateFlow<Int?> = _term.asStateFlow()

    var employmentStatus: String? = null
    var depositAccountId: Long? = null
    val scheduleExpanded = MutableStateFlow(false)

    private val _quote = MutableStateFlow<QuoteState>(QuoteState.Idle)
    val quote: StateFlow<QuoteState> = _quote.asStateFlow()

    private val _submitting = MutableStateFlow(false)
    val submitting: StateFlow<Boolean> = _submitting.asStateFlow()

    private val _applyError = MutableStateFlow<String?>(null)
    val applyError: StateFlow<String?> = _applyError.asStateFlow()

    private val _result = MutableStateFlow<LoanApplication?>(null)
    val result: StateFlow<LoanApplication?> = _result.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 2)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    private var loansJob: Job? = null
    private var applicationsJob: Job? = null
    private var applyJob: Job? = null
    private var quoteJob: Job? = null
    private var lastQuoteRequest: LoanQuoteRequest? = null

    init {
        loadLoans()
        loadApplications()
        loadApplyData()
    }

    val selectedProduct: LoanProduct?
        get() = _applyData.value.dataOrNull?.products?.firstOrNull { it.code == _productCode.value }

    /** Refreshes lists in the background (e.g. returning from a payment) without showing a spinner. */
    fun refreshAll() {
        loadLoans()
        loadApplications()
    }

    fun loadLoans() {
        loansJob?.cancel()
        loansJob = reload(_loans) { repository.loans() }
    }

    fun loadApplications() {
        applicationsJob?.cancel()
        applicationsJob = reload(_applications) { repository.loanApplications() }
    }

    fun loadApplyData() {
        applyJob?.cancel()
        val previous = _applyData.value.dataOrNull
        _applyData.value = if (previous != null) UiState.Content(previous, refreshing = true) else UiState.Loading
        applyJob = viewModelScope.launch {
            val productsCall = async { repository.loanProducts() }
            val summaryCall = async { repository.meSummary() }
            val products = productsCall.await()
            val summary = summaryCall.await()
            val error = (products as? ApiResult.Error) ?: (summary as? ApiResult.Error)
            if (error != null) {
                if (previous != null) {
                    _applyData.value = UiState.Content(previous)
                    report(error)
                } else {
                    _applyData.value = UiState.Error(error.message)
                }
                return@launch
            }
            val response = products.getOrNull()
            val data = LoanApplyData(
                products = response?.products.orEmpty().filter { !it.code.isNullOrBlank() },
                employmentStatuses = response?.employmentStatuses.orEmpty(),
                checkingAccounts = summary.getOrNull()?.accounts.orEmpty()
                    .filter { it.category?.uppercase(Locale.ROOT) == "CHK" && it.id != null },
            )
            _applyData.value = if (data.products.isEmpty()) UiState.Empty else UiState.Content(data)
            if (depositAccountId == null || data.checkingAccounts.none { it.id == depositAccountId }) {
                depositAccountId = data.checkingAccounts.singleOrNull()?.id
            }
            if (data.products.none { it.code == _productCode.value }) _productCode.value = null
        }
    }

    fun selectProduct(code: String) {
        if (_productCode.value == code) return
        val product = _applyData.value.dataOrNull?.products?.firstOrNull { it.code == code } ?: return
        _productCode.value = code
        _term.value = LoanRules.clampTerm(product.defaultTerm, product)
        _quote.value = QuoteState.Idle
        lastQuoteRequest = null
    }

    fun setTerm(term: Int) {
        val product = selectedProduct ?: return
        _term.value = LoanRules.clampTerm(term, product)
    }

    fun stepTerm(up: Boolean) {
        val product = selectedProduct ?: return
        _term.value = LoanRules.stepTerm(_term.value ?: LoanRules.clampTerm(null, product), up, product)
    }

    /** Debounced live quote; [amountUsd] null or out of range clears it. */
    fun requestQuote(amountUsd: BigDecimal?) {
        val product = selectedProduct
        val term = _term.value
        val code = product?.code
        if (product == null || code == null || term == null ||
            LoanRules.checkAmount(amountUsd, product) != LoanRules.AmountCheck.OK || !LoanRules.isTermValid(term, product)
        ) {
            quoteJob?.cancel()
            lastQuoteRequest = null
            _quote.value = QuoteState.Idle
            return
        }
        val request = LoanQuoteRequest(code, amountUsd!!, term)
        if (request == lastQuoteRequest && _quote.value !is QuoteState.Error) return
        lastQuoteRequest = request
        quoteJob?.cancel()
        quoteJob = viewModelScope.launch {
            delay(QUOTE_DEBOUNCE_MS)
            _quote.value = QuoteState.Loading
            _quote.value = when (val result = repository.loanQuote(request)) {
                is ApiResult.Success -> QuoteState.Ready(result.data)
                is ApiResult.Error -> QuoteState.Error(result.message)
            }
        }
    }

    /** Call after validating every field. */
    fun submit(request: LoanApplicationRequest) {
        if (_submitting.value) return
        _submitting.value = true
        _applyError.value = null
        viewModelScope.launch {
            when (val result = repository.applyForLoan(request)) {
                is ApiResult.Success -> {
                    _result.value = result.data
                    refreshAll()
                }
                is ApiResult.Error -> if (!result.isSessionExpired) _applyError.value = result.message
            }
            _submitting.value = false
        }
    }

    /** Clears the result to start a new application (keeps the chosen product). */
    fun newApplication() {
        _result.value = null
        _applyError.value = null
    }

    private fun <T> reload(target: MutableStateFlow<UiState<List<T>>>, call: suspend () -> ApiResult<List<T>>): Job {
        val previous = target.value.dataOrNull
        target.value = if (previous != null) UiState.Content(previous, refreshing = true) else UiState.Loading
        return viewModelScope.launch {
            when (val result = call()) {
                is ApiResult.Success -> target.value = if (result.data.isEmpty()) UiState.Empty else UiState.Content(result.data)
                is ApiResult.Error -> if (previous != null) {
                    target.value = UiState.Content(previous)
                    report(result)
                } else {
                    target.value = UiState.Error(result.message)
                }
            }
        }
    }

    private fun report(error: ApiResult.Error) {
        if (!error.isSessionExpired) _messages.tryEmit(error.message)
    }

    companion object {
        const val TAB_MY = 0
        const val TAB_APPLY = 1
        const val TAB_APPLICATIONS = 2
        private const val QUOTE_DEBOUNCE_MS = 400L
    }
}
