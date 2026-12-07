package xyz.digitalbank.demo.ui.pay

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import xyz.digitalbank.demo.data.BankRepository
import xyz.digitalbank.demo.data.model.Account
import xyz.digitalbank.demo.ui.common.ApiResult
import xyz.digitalbank.demo.ui.common.UiState
import java.math.BigDecimal

class TransferBetweenAccountsViewModel(application: Application) : AndroidViewModel(application) {

    data class Result(val amountUsd: BigDecimal, val from: Account?, val to: Account?)

    data class Form(
        val fromAccountId: Long? = null,
        val toAccountId: Long? = null,
        val busy: Boolean = false,
        val fieldErrors: Map<PayField, FieldError> = emptyMap(),
        val error: String? = null,
        val result: Result? = null,
    )

    private val repository = BankRepository(application)
    private val keys = IdempotencyKeys()
    private var loadJob: Job? = null

    /** The user's checking and savings accounts (GET me/summary). */
    private val _accounts = MutableStateFlow<UiState<List<Account>>>(UiState.Loading)
    val accounts: StateFlow<UiState<List<Account>>> = _accounts.asStateFlow()

    private val _form = MutableStateFlow(Form())
    val form: StateFlow<Form> = _form.asStateFlow()

    init {
        load()
    }

    fun load() {
        loadJob?.cancel()
        val previous = _accounts.value.dataOrNull
        _accounts.value = if (previous != null) UiState.Content(previous, refreshing = true) else UiState.Loading
        loadJob = viewModelScope.launch {
            when (val result = fetchAccounts()) {
                is ApiResult.Success -> {
                    val list = result.data
                    _accounts.value = if (list.isEmpty()) UiState.Empty else UiState.Content(list)
                    _form.update { form ->
                        val from = form.fromAccountId?.takeIf { id -> list.any { it.id == id } }
                            ?: (list.firstOrNull { it.category == BillPayRules.CHECKING } ?: list.firstOrNull())?.id
                        val to = form.toAccountId?.takeIf { id -> id != from && list.any { it.id == id } }
                            ?: list.firstOrNull { it.id != from }?.id
                        form.copy(fromAccountId = from, toAccountId = to)
                    }
                }
                is ApiResult.Error -> _accounts.value = if (previous != null) UiState.Content(previous) else UiState.Error(result.message)
            }
        }
    }

    /** Picking the account already chosen on the other side swaps them. */
    fun selectFrom(id: Long?) = _form.update {
        val to = if (id == it.toAccountId) it.fromAccountId else it.toAccountId
        it.copy(fromAccountId = id, toAccountId = to, fieldErrors = it.fieldErrors - PayField.FROM_ACCOUNT - PayField.TO_ACCOUNT)
    }

    fun selectTo(id: Long?) = _form.update {
        val from = if (id == it.fromAccountId) it.toAccountId else it.fromAccountId
        it.copy(fromAccountId = from, toAccountId = id, fieldErrors = it.fieldErrors - PayField.FROM_ACCOUNT - PayField.TO_ACCOUNT)
    }

    fun swap() = _form.update { it.copy(fromAccountId = it.toAccountId, toAccountId = it.fromAccountId) }

    fun clearFieldError(field: PayField) {
        if (field in _form.value.fieldErrors) _form.update { it.copy(fieldErrors = it.fieldErrors - field) }
    }

    /** POST account/{from}/transfer, then reloads balances. The Idempotency-Key is reused when retrying the same transfer. */
    fun submit(amountText: String?) {
        val form = _form.value
        if (form.busy || form.result != null) return
        when (val validated = TransferInput(form.fromAccountId, form.toAccountId, amountText).validate()) {
            is Validated.Invalid -> _form.update { it.copy(fieldErrors = validated.errors, error = null) }
            is Validated.Valid -> {
                val request = validated.value
                val key = keys.keyFor(request)
                _form.update { it.copy(busy = true, fieldErrors = emptyMap(), error = null) }
                viewModelScope.launch {
                    when (val result = repository.transfer(request.fromAccountId, request.toAccountId, request.amountUsd, key)) {
                        is ApiResult.Success -> {
                            keys.reset()
                            val refreshed = fetchAccounts().getOrNull()
                            if (refreshed != null) _accounts.value = if (refreshed.isEmpty()) UiState.Empty else UiState.Content(refreshed)
                            _form.update {
                                it.copy(
                                    busy = false,
                                    result = Result(
                                        request.amountUsd,
                                        refreshed?.firstOrNull { a -> a.id == request.fromAccountId },
                                        refreshed?.firstOrNull { a -> a.id == request.toAccountId },
                                    ),
                                )
                            }
                        }
                        is ApiResult.Error -> _form.update {
                            it.copy(busy = false, error = result.message.takeUnless { result.isSessionExpired })
                        }
                    }
                }
            }
        }
    }

    fun newTransfer() = _form.update { Form(fromAccountId = it.fromAccountId, toAccountId = it.toAccountId) }

    private suspend fun fetchAccounts(): ApiResult<List<Account>> = repository.meSummary().map { summary ->
        summary.accounts.orEmpty().filter { it.category == BillPayRules.CHECKING || it.category == BillPayRules.SAVINGS }
    }
}
