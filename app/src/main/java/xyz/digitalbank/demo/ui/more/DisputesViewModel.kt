package xyz.digitalbank.demo.ui.more

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import xyz.digitalbank.demo.data.BankRepository
import xyz.digitalbank.demo.data.model.Dispute
import xyz.digitalbank.demo.data.model.DisputeRequest
import xyz.digitalbank.demo.data.model.TransactionSummary
import xyz.digitalbank.demo.ui.common.ApiResult
import xyz.digitalbank.demo.ui.common.UiState

/** Data for the "Dispute a transaction" form. */
data class DisputeFormData(val eligible: List<TransactionSummary>, val reasons: Map<String, String>)

sealed class DisputesEvent {
    data class Message(val text: String) : DisputesEvent()
    object Withdrawn : DisputesEvent()
    object Submitted : DisputesEvent()
}

class DisputesViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = BankRepository(application)

    private val _disputes = MutableStateFlow<UiState<List<Dispute>>>(UiState.Loading)
    val disputes: StateFlow<UiState<List<Dispute>>> = _disputes.asStateFlow()

    private val _formOpen = MutableStateFlow(false)
    val formOpen: StateFlow<Boolean> = _formOpen.asStateFlow()

    private val _form = MutableStateFlow<UiState<DisputeFormData>>(UiState.Loading)
    val form: StateFlow<UiState<DisputeFormData>> = _form.asStateFlow()

    private val _selectedTransactionId = MutableStateFlow<Long?>(null)
    val selectedTransactionId: StateFlow<Long?> = _selectedTransactionId.asStateFlow()

    private val _selectedReason = MutableStateFlow<String?>(null)
    val selectedReason: StateFlow<String?> = _selectedReason.asStateFlow()

    /** True when the screen was opened for a transaction that isn't in the eligible list. */
    private val _notEligible = MutableStateFlow(false)
    val notEligible: StateFlow<Boolean> = _notEligible.asStateFlow()

    private val _submitting = MutableStateFlow(false)
    val submitting: StateFlow<Boolean> = _submitting.asStateFlow()

    /** Error from the last submit (e.g. a 400 message), shown in the form. */
    private val _formError = MutableStateFlow<String?>(null)
    val formError: StateFlow<String?> = _formError.asStateFlow()

    private val _withdrawing = MutableStateFlow<Set<Long>>(emptySet())
    val withdrawing: StateFlow<Set<Long>> = _withdrawing.asStateFlow()

    /** Description of the transaction of the last submitted dispute (success banner), or null. */
    private val _submittedFor = MutableStateFlow<String?>(null)
    val submittedFor: StateFlow<String?> = _submittedFor.asStateFlow()

    private val _events = MutableSharedFlow<DisputesEvent>(extraBufferCapacity = 4)
    val events: SharedFlow<DisputesEvent> = _events.asSharedFlow()

    private var started = false
    private var pendingPreselect: Long? = null
    private var loadJob: Job? = null
    private var formJob: Job? = null

    init {
        load()
    }

    /** Applies the fragment's "transactionId" argument once (opens the form with it preselected). */
    fun start(transactionId: Long?) {
        if (started) return
        started = true
        if (transactionId != null) openForm(transactionId)
    }

    fun load() {
        loadJob?.cancel()
        val previous = _disputes.value.dataOrNull
        _disputes.value = if (previous != null) UiState.Content(previous, refreshing = true) else UiState.Loading
        loadJob = viewModelScope.launch {
            when (val result = repository.disputes()) {
                is ApiResult.Success -> publish(result.data)
                is ApiResult.Error -> if (previous != null) {
                    publish(previous)
                    report(result)
                } else {
                    _disputes.value = UiState.Error(result.message)
                }
            }
        }
    }

    fun openForm(preselectTransactionId: Long? = null) {
        _formOpen.value = true
        _notEligible.value = false
        _selectedTransactionId.value = null
        _selectedReason.value = null
        _formError.value = null
        pendingPreselect = preselectTransactionId
        loadForm()
    }

    fun closeForm() {
        _formOpen.value = false
        _notEligible.value = false
        pendingPreselect = null
    }

    fun loadForm() {
        formJob?.cancel()
        val previous = _form.value.dataOrNull
        _form.value = if (previous != null) UiState.Content(previous, refreshing = true) else UiState.Loading
        formJob = viewModelScope.launch {
            val eligibleCall = async { repository.disputeEligibleTransactions() }
            val reasonsCall = async { repository.disputeReasons() }
            val eligible = eligibleCall.await()
            val reasons = reasonsCall.await()
            val error = (eligible as? ApiResult.Error) ?: (reasons as? ApiResult.Error)
            if (error != null) {
                if (previous != null) {
                    _form.value = UiState.Content(previous)
                    report(error)
                } else {
                    _form.value = UiState.Error(error.message)
                }
                return@launch
            }
            val data = DisputeFormData(eligible.getOrNull().orEmpty(), reasons.getOrNull().orEmpty())
            _form.value = UiState.Content(data)
            applyPreselect(data)
        }
    }

    private fun applyPreselect(data: DisputeFormData) {
        val requested = pendingPreselect ?: run {
            // Keep the current choice only if it is still eligible after a refresh.
            if (data.eligible.none { it.id == _selectedTransactionId.value }) _selectedTransactionId.value = null
            return
        }
        pendingPreselect = null
        when (val result = DisputeRules.preselect(data.eligible, requested)) {
            is DisputeRules.Preselect.Found -> {
                _selectedTransactionId.value = result.transaction.id
                _notEligible.value = false
            }
            DisputeRules.Preselect.NotEligible -> {
                _selectedTransactionId.value = null
                _notEligible.value = true
            }
            DisputeRules.Preselect.None -> Unit
        }
    }

    fun selectTransaction(id: Long?) {
        _selectedTransactionId.value = id
        if (id != null) _notEligible.value = false
    }

    fun selectReason(code: String?) {
        _selectedReason.value = code
    }

    /** Call after validating with [DisputeRules]. */
    fun submit(transactionId: Long, reason: String, details: String?) {
        if (_submitting.value) return
        _submitting.value = true
        _formError.value = null
        viewModelScope.launch {
            val description = _form.value.dataOrNull?.eligible?.firstOrNull { it.id == transactionId }?.description
            when (val result = repository.createDispute(DisputeRequest(transactionId, reason, details?.trim()?.takeIf { it.isNotEmpty() }))) {
                is ApiResult.Success -> {
                    _submittedFor.value = result.data.transactionDescription ?: description.orEmpty()
                    _formOpen.value = false
                    _selectedTransactionId.value = null
                    _selectedReason.value = null
                    _form.value = UiState.Loading
                    _events.tryEmit(DisputesEvent.Submitted)
                    load()
                }
                is ApiResult.Error -> if (!result.isSessionExpired) _formError.value = result.message
            }
            _submitting.value = false
        }
    }

    fun withdraw(dispute: Dispute) {
        val id = dispute.id ?: return
        if (id in _withdrawing.value || !DisputeRules.canWithdraw(dispute.status)) return
        _withdrawing.update { it + id }
        viewModelScope.launch {
            when (val result = repository.withdrawDispute(id)) {
                is ApiResult.Success -> {
                    val list = _disputes.value.dataOrNull.orEmpty()
                    publish(list.map { if (it.id == id) result.data else it })
                    _events.tryEmit(DisputesEvent.Withdrawn)
                }
                is ApiResult.Error -> report(result)
            }
            _withdrawing.update { it - id }
        }
    }

    fun dismissSuccess() {
        _submittedFor.value = null
    }

    private fun publish(list: List<Dispute>) {
        _disputes.value = if (list.isEmpty()) UiState.Empty else UiState.Content(list)
    }

    private fun report(error: ApiResult.Error) {
        if (!error.isSessionExpired) _events.tryEmit(DisputesEvent.Message(error.message))
    }
}
