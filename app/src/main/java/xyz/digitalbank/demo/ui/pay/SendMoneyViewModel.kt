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
import xyz.digitalbank.demo.data.BankRepository
import xyz.digitalbank.demo.data.model.P2pLimits
import xyz.digitalbank.demo.data.model.P2pPayment
import xyz.digitalbank.demo.data.model.P2pPreview
import xyz.digitalbank.demo.data.model.P2pRequest
import xyz.digitalbank.demo.ui.common.ApiResult
import xyz.digitalbank.demo.ui.common.Nav
import xyz.digitalbank.demo.ui.common.UiState

class SendMoneyViewModel(application: Application, private val handle: SavedStateHandle) : AndroidViewModel(application) {

    enum class Step { FORM, REVIEW, SUCCESS }

    data class SendState(
        val step: Step = Step.FORM,
        val fromAccountId: Long? = null,
        val busy: Boolean = false,
        val fieldErrors: Map<PayField, FieldError> = emptyMap(),
        /** Backend error of the review (preview) call. */
        val formError: String? = null,
        val request: P2pRequest? = null,
        val preview: P2pPreview? = null,
        /** Backend error of the send call (shown on the review step; retry reuses the Idempotency-Key). */
        val sendError: String? = null,
        val payment: P2pPayment? = null,
    )

    data class DetailState(val reference: String, val payment: P2pPayment?, val loading: Boolean, val error: String? = null)

    private val repository = BankRepository(application)
    private val keys = IdempotencyKeys()

    private val _section = MutableStateFlow(
        handle.get<Int>(KEY_SECTION) ?: if (handle.get<String>(Nav.ARG_SECTION) == Nav.SECTION_HISTORY) SECTION_HISTORY else SECTION_SEND,
    )
    val section: StateFlow<Int> = _section.asStateFlow()

    private val _limits = MutableStateFlow<UiState<P2pLimits>>(UiState.Loading)
    val limits: StateFlow<UiState<P2pLimits>> = _limits.asStateFlow()

    private val _send = MutableStateFlow(SendState())
    val send: StateFlow<SendState> = _send.asStateFlow()

    private val _history = MutableStateFlow<UiState<List<P2pPayment>>>(UiState.Loading)
    val history: StateFlow<UiState<List<P2pPayment>>> = _history.asStateFlow()

    private val _detail = MutableStateFlow<DetailState?>(null)
    val detail: StateFlow<DetailState?> = _detail.asStateFlow()

    /** One-shot events: [EVENT_SENT] after a successful payment, or an error message for a snackbar. */
    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 2)
    val events: SharedFlow<String> = _events.asSharedFlow()

    private var historyJob: Job? = null
    private var detailJob: Job? = null

    init {
        loadLimits()
        loadHistory()
    }

    fun selectSection(section: Int) {
        _section.value = section
        handle[KEY_SECTION] = section
    }

    fun loadLimits() {
        val previous = _limits.value.dataOrNull
        _limits.value = if (previous != null) UiState.Content(previous, refreshing = true) else UiState.Loading
        viewModelScope.launch {
            when (val result = repository.p2pLimits()) {
                is ApiResult.Success -> {
                    _limits.value = UiState.Content(result.data)
                    val accounts = result.data.fundingAccounts.orEmpty()
                    _send.update { state ->
                        if (accounts.any { it.id == state.fromAccountId }) state else state.copy(fromAccountId = accounts.firstOrNull()?.id)
                    }
                }
                is ApiResult.Error -> _limits.value = if (previous != null) UiState.Content(previous) else UiState.Error(result.message)
            }
        }
    }

    fun loadHistory() {
        historyJob?.cancel()
        val previous = _history.value.dataOrNull
        _history.value = if (previous != null) UiState.Content(previous, refreshing = true) else UiState.Loading
        historyJob = viewModelScope.launch {
            when (val result = repository.p2pHistory()) {
                is ApiResult.Success -> _history.value = if (result.data.isEmpty()) UiState.Empty else UiState.Content(result.data)
                is ApiResult.Error -> if (previous != null) {
                    _history.value = UiState.Content(previous)
                    if (!result.isSessionExpired) _events.tryEmit(result.message)
                } else {
                    _history.value = UiState.Error(result.message)
                }
            }
        }
    }

    fun selectFromAccount(id: Long?) = _send.update { it.copy(fromAccountId = id, fieldErrors = it.fieldErrors - PayField.FROM_ACCOUNT) }

    fun clearFieldError(field: PayField) {
        if (field in _send.value.fieldErrors) _send.update { it.copy(fieldErrors = it.fieldErrors - field) }
    }

    /** Validates the form and asks the backend for a preview (no money moves). */
    fun review(recipient: String?, amountText: String?, memo: String?) {
        val state = _send.value
        if (state.busy || state.step != Step.FORM) return
        when (val validated = SendMoneyInput(state.fromAccountId, recipient, amountText, memo).validate()) {
            is Validated.Invalid -> _send.update { it.copy(fieldErrors = validated.errors, formError = null) }
            is Validated.Valid -> {
                val request = validated.value
                _send.update { it.copy(busy = true, fieldErrors = emptyMap(), formError = null) }
                viewModelScope.launch {
                    when (val result = repository.p2pPreview(request)) {
                        is ApiResult.Success -> _send.update {
                            it.copy(busy = false, step = Step.REVIEW, request = request, preview = result.data, sendError = null)
                        }
                        is ApiResult.Error -> _send.update {
                            it.copy(busy = false, formError = result.message.takeUnless { result.isSessionExpired })
                        }
                    }
                }
            }
        }
    }

    /** Back from the review step to the (still filled) form. */
    fun edit() = _send.update {
        if (it.busy) it else it.copy(step = Step.FORM, preview = null, sendError = null)
    }

    /** Sends the reviewed payment. The Idempotency-Key is kept for retries of this same review. */
    fun confirm() {
        val state = _send.value
        val request = state.request ?: return
        if (state.busy || state.step != Step.REVIEW) return
        val key = keys.keyFor(request)
        _send.update { it.copy(busy = true, sendError = null) }
        viewModelScope.launch {
            when (val result = repository.p2pSend(request, key)) {
                is ApiResult.Success -> {
                    keys.reset()
                    _send.update { it.copy(busy = false, step = Step.SUCCESS, payment = result.data) }
                    _events.tryEmit(EVENT_SENT)
                    loadLimits()
                    loadHistory()
                }
                is ApiResult.Error -> _send.update {
                    it.copy(busy = false, sendError = result.message.takeUnless { result.isSessionExpired })
                }
            }
        }
    }

    /** Clears the form state for a new payment (keeps the selected account). */
    fun sendAnother() = _send.update { SendState(fromAccountId = it.fromAccountId) }

    fun openDetail(payment: P2pPayment) {
        val reference = payment.reference ?: return
        detailJob?.cancel()
        _detail.value = DetailState(reference, payment, loading = true)
        detailJob = viewModelScope.launch {
            val result = repository.p2pPayment(reference)
            _detail.update { current ->
                if (current == null || current.reference != reference) return@update current
                when (result) {
                    is ApiResult.Success -> current.copy(payment = result.data, loading = false, error = null)
                    is ApiResult.Error -> current.copy(loading = false, error = result.message.takeUnless { result.isSessionExpired })
                }
            }
        }
    }

    fun closeDetail() {
        detailJob?.cancel()
        _detail.value = null
    }

    companion object {
        const val SECTION_SEND = 0
        const val SECTION_HISTORY = 1
        const val EVENT_SENT = "\u0000sent"
        private const val KEY_SECTION = "send_money_section"
    }
}
