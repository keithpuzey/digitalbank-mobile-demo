package xyz.digitalbank.demo.ui.pay

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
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
import xyz.digitalbank.demo.data.model.Account
import xyz.digitalbank.demo.data.model.BillPaySummary
import xyz.digitalbank.demo.data.model.BillPaymentHistory
import xyz.digitalbank.demo.data.model.BudgetCategory
import xyz.digitalbank.demo.data.model.Payee
import xyz.digitalbank.demo.data.model.ScheduledPayment
import xyz.digitalbank.demo.data.ofCategory
import xyz.digitalbank.demo.ui.common.ApiResult
import xyz.digitalbank.demo.ui.common.UiState
import java.time.LocalDate

class BillPayViewModel(application: Application, private val handle: SavedStateHandle) : AndroidViewModel(application) {

    data class PayForm(
        val payeeId: Long? = null,
        val fromAccountId: Long? = null,
        val date: LocalDate = LocalDate.now(),
        val frequency: String = BillPayRules.ONCE,
        val busy: Boolean = false,
        val fieldErrors: Map<PayField, FieldError> = emptyMap(),
        val error: String? = null,
        val result: ScheduledPayment? = null,
    ) {
        val isPayNow: Boolean get() = BillPayRules.isPayNow(date, frequency)
    }

    data class PayeeForm(
        val categoryCode: String = BillPayRules.DEFAULT_CATEGORY,
        val busy: Boolean = false,
        val fieldErrors: Map<PayField, FieldError> = emptyMap(),
        val error: String? = null,
        val saved: Boolean = false,
    )

    private val repository = BankRepository(application)
    private val keys = IdempotencyKeys()

    private val _section = MutableStateFlow(handle.get<Int>(KEY_SECTION) ?: SECTION_PAY)
    val section: StateFlow<Int> = _section.asStateFlow()

    private val _summary = MutableStateFlow<UiState<BillPaySummary>>(UiState.Loading)
    val summary: StateFlow<UiState<BillPaySummary>> = _summary.asStateFlow()

    private val _payees = MutableStateFlow<UiState<List<Payee>>>(UiState.Loading)
    val payees: StateFlow<UiState<List<Payee>>> = _payees.asStateFlow()

    private val _accounts = MutableStateFlow<UiState<List<Account>>>(UiState.Loading)
    val accounts: StateFlow<UiState<List<Account>>> = _accounts.asStateFlow()

    private val _scheduled = MutableStateFlow<UiState<List<ScheduledPayment>>>(UiState.Loading)
    val scheduled: StateFlow<UiState<List<ScheduledPayment>>> = _scheduled.asStateFlow()

    private val _history = MutableStateFlow<UiState<List<BillPaymentHistory>>>(UiState.Loading)
    val history: StateFlow<UiState<List<BillPaymentHistory>>> = _history.asStateFlow()

    private val _categories = MutableStateFlow<List<BudgetCategory>>(emptyList())
    val categories: StateFlow<List<BudgetCategory>> = _categories.asStateFlow()

    private val _form = MutableStateFlow(PayForm())
    val form: StateFlow<PayForm> = _form.asStateFlow()

    private val _payeeForm = MutableStateFlow(PayeeForm())
    val payeeForm: StateFlow<PayeeForm> = _payeeForm.asStateFlow()

    /** Ids of scheduled payments / payees with a running cancel / delete request. */
    private val _pending = MutableStateFlow<Set<Long>>(emptySet())
    val pending: StateFlow<Set<Long>> = _pending.asStateFlow()

    /** One-shot messages for a snackbar, or [EVENT_PAID]. */
    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val events: SharedFlow<String> = _events.asSharedFlow()

    private val jobs = mutableMapOf<String, Job>()

    init {
        refreshAll()
    }

    fun selectSection(section: Int) {
        _section.value = section
        handle[KEY_SECTION] = section
    }

    fun refreshAll() {
        loadSummary()
        loadPayees()
        loadAccounts()
        loadScheduled()
        loadHistory()
    }

    fun loadSummary() = load("summary", _summary, emptyIsContent = true) { repository.billPaySummary() }

    fun loadPayees() = load("payees", _payees, onLoaded = { list ->
        _form.update { form -> if (list.any { it.id == form.payeeId }) form else form.copy(payeeId = list.firstOrNull()?.id) }
    }) { repository.payees() }

    fun loadAccounts() = load("accounts", _accounts, onLoaded = { list ->
        _form.update { form -> if (list.any { it.id == form.fromAccountId }) form else form.copy(fromAccountId = list.firstOrNull()?.id) }
    }) { repository.meSummary().map { it.accounts.orEmpty().ofCategory(BillPayRules.CHECKING) } }

    fun loadScheduled() = load("scheduled", _scheduled) { repository.scheduledPayments() }

    fun loadHistory() = load("history", _history) { repository.billPayHistory() }

    /** Pay form + its pickers (payees and checking accounts). */
    fun loadForm() {
        if (_payees.value !is UiState.Content) loadPayees()
        if (_accounts.value !is UiState.Content) loadAccounts()
    }

    fun loadCategories() {
        if (_categories.value.isNotEmpty() || jobs["categories"]?.isActive == true) return
        jobs["categories"] = viewModelScope.launch {
            repository.budgetCategories().onSuccess { _categories.value = it }
        }
    }

    // ---- Pay a bill ----

    fun selectPayee(id: Long?) = _form.update { it.copy(payeeId = id, fieldErrors = it.fieldErrors - PayField.PAYEE) }

    fun selectFromAccount(id: Long?) = _form.update { it.copy(fromAccountId = id, fieldErrors = it.fieldErrors - PayField.FROM_ACCOUNT) }

    fun selectDate(date: LocalDate) = _form.update { it.copy(date = date, fieldErrors = it.fieldErrors - PayField.DATE) }

    fun selectFrequency(code: String) = _form.update { it.copy(frequency = code, fieldErrors = it.fieldErrors - PayField.FREQUENCY) }

    fun clearFieldError(field: PayField) {
        if (field in _form.value.fieldErrors) _form.update { it.copy(fieldErrors = it.fieldErrors - field) }
    }

    /** POST billpay/payments; the Idempotency-Key is reused when the same payment is retried. */
    fun submit(amountText: String?, memo: String?) {
        val form = _form.value
        if (form.busy || form.result != null) return
        val input = BillPaymentInput(form.payeeId, form.fromAccountId, amountText, form.date, form.frequency, memo)
        when (val validated = input.validate()) {
            is Validated.Invalid -> _form.update { it.copy(fieldErrors = validated.errors, error = null) }
            is Validated.Valid -> {
                val request = validated.value
                val key = keys.keyFor(request)
                _form.update { it.copy(busy = true, fieldErrors = emptyMap(), error = null) }
                viewModelScope.launch {
                    when (val result = repository.schedulePayment(request, key)) {
                        is ApiResult.Success -> {
                            keys.reset()
                            _form.update { it.copy(busy = false, result = result.data) }
                            _events.tryEmit(EVENT_PAID)
                            loadSummary()
                            loadScheduled()
                            loadHistory()
                            loadAccounts()
                        }
                        is ApiResult.Error -> _form.update {
                            it.copy(busy = false, error = result.message.takeUnless { result.isSessionExpired })
                        }
                    }
                }
            }
        }
    }

    /** Back to an empty form (keeps payee and account). */
    fun newPayment() = _form.update { PayForm(payeeId = it.payeeId, fromAccountId = it.fromAccountId) }

    // ---- Scheduled ----

    fun cancelPayment(payment: ScheduledPayment) {
        val id = payment.id ?: return
        if (id in _pending.value) return
        _pending.update { it + id }
        viewModelScope.launch {
            when (val result = repository.cancelPayment(id)) {
                is ApiResult.Success -> {
                    _scheduled.update { state ->
                        val list = state.dataOrNull ?: return@update state
                        UiState.Content(list.map { if (it.id == id) result.data else it })
                    }
                    message(R.string.bill_pay_cancelled)
                    loadSummary()
                    loadScheduled()
                }
                is ApiResult.Error -> report(result)
            }
            _pending.update { it - id }
        }
    }

    // ---- Payees ----

    fun openPayeeForm() {
        _payeeForm.value = PayeeForm()
        loadCategories()
    }

    fun selectPayeeCategory(code: String) = _payeeForm.update { it.copy(categoryCode = code) }

    fun clearPayeeFieldError(field: PayField) {
        if (field in _payeeForm.value.fieldErrors) _payeeForm.update { it.copy(fieldErrors = it.fieldErrors - field) }
    }

    fun addPayee(name: String?, accountReference: String?) {
        val form = _payeeForm.value
        if (form.busy) return
        when (val validated = PayeeInput(name, accountReference, form.categoryCode).validate()) {
            is Validated.Invalid -> _payeeForm.update { it.copy(fieldErrors = validated.errors, error = null) }
            is Validated.Valid -> {
                _payeeForm.update { it.copy(busy = true, fieldErrors = emptyMap(), error = null) }
                viewModelScope.launch {
                    when (val result = repository.addPayee(validated.value)) {
                        is ApiResult.Success -> {
                            _payeeForm.update { it.copy(busy = false, saved = true) }
                            _form.update { it.copy(payeeId = result.data.id ?: it.payeeId) }
                            message(R.string.bill_pay_payee_added, result.data.name.orEmpty())
                            loadPayees()
                        }
                        is ApiResult.Error -> _payeeForm.update {
                            it.copy(busy = false, error = result.message.takeUnless { result.isSessionExpired })
                        }
                    }
                }
            }
        }
    }

    fun deletePayee(payee: Payee) {
        val id = payee.id ?: return
        if (id in _pending.value) return
        _pending.update { it + id }
        viewModelScope.launch {
            when (val result = repository.deletePayee(id)) {
                is ApiResult.Success -> {
                    _payees.update { state ->
                        val list = state.dataOrNull ?: return@update state
                        val remaining = list.filterNot { it.id == id }
                        if (remaining.isEmpty()) UiState.Empty else UiState.Content(remaining)
                    }
                    _form.update { if (it.payeeId == id) it.copy(payeeId = _payees.value.dataOrNull?.firstOrNull()?.id) else it }
                    message(R.string.bill_pay_payee_deleted, payee.name.orEmpty())
                }
                is ApiResult.Error -> report(result)
            }
            _pending.update { it - id }
        }
    }

    // ---- helpers ----

    private fun <T> load(
        name: String,
        flow: MutableStateFlow<UiState<T>>,
        emptyIsContent: Boolean = false,
        onLoaded: (T) -> Unit = {},
        call: suspend () -> ApiResult<T>,
    ) {
        jobs[name]?.cancel()
        val previous = flow.value.dataOrNull
        flow.value = if (previous != null) UiState.Content(previous, refreshing = true) else UiState.Loading
        jobs[name] = viewModelScope.launch {
            when (val result = call()) {
                is ApiResult.Success -> {
                    val data = result.data
                    flow.value = if (!emptyIsContent && data is List<*> && data.isEmpty()) UiState.Empty else UiState.Content(data)
                    onLoaded(data)
                }
                is ApiResult.Error -> if (previous != null) {
                    flow.value = UiState.Content(previous)
                    report(result)
                } else {
                    flow.value = UiState.Error(result.message)
                }
            }
        }
    }

    private fun message(resId: Int, vararg args: Any) {
        _events.tryEmit(getApplication<Application>().getString(resId, *args))
    }

    private fun report(error: ApiResult.Error) {
        if (!error.isSessionExpired) _events.tryEmit(error.message)
    }

    companion object {
        const val SECTION_PAY = 0
        const val SECTION_SCHEDULED = 1
        const val SECTION_HISTORY = 2
        const val SECTION_PAYEES = 3
        const val EVENT_PAID = "\u0000paid"
        private const val KEY_SECTION = "bill_pay_section"
    }
}
