package xyz.digitalbank.demo.ui.plan

import android.app.Application
import android.net.Uri
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import xyz.digitalbank.demo.R
import xyz.digitalbank.demo.data.model.Account
import xyz.digitalbank.demo.data.model.Statement
import xyz.digitalbank.demo.ui.common.ApiResult
import xyz.digitalbank.demo.ui.common.UiState
import java.io.IOException
import java.time.LocalDate

data class StatementsSetup(val accounts: List<Account>, val months: List<String>)

/** Statement period sent to the API: a month ("2026-11") or a from/to range. */
data class StatementQuery(val accountId: Long, val month: String? = null, val from: String? = null, val to: String? = null)

sealed interface StatementUi {
    object Idle : StatementUi
    object Loading : StatementUi
    data class Loaded(val query: StatementQuery, val statement: Statement) : StatementUi

    /** Inline error (e.g. 400 "A statement can cover at most 366 days."). */
    data class Failed(val message: String) : StatementUi
}

enum class CsvPurpose { SAVE, SHARE }

data class CsvFile(val fileName: String, val text: String, val purpose: CsvPurpose, val periodLabel: String?)

class StatementsViewModel(application: Application) : PlanViewModel(application) {

    private val _setup = MutableStateFlow<UiState<StatementsSetup>>(UiState.Loading)
    val setup: StateFlow<UiState<StatementsSetup>> = _setup.asStateFlow()

    private val _accountId = MutableStateFlow<Long?>(null)
    val accountId: StateFlow<Long?> = _accountId.asStateFlow()

    private val _month = MutableStateFlow<String?>(null)
    val month: StateFlow<String?> = _month.asStateFlow()

    private val _rangeMode = MutableStateFlow(false)
    val rangeMode: StateFlow<Boolean> = _rangeMode.asStateFlow()

    private val _statement = MutableStateFlow<StatementUi>(StatementUi.Idle)
    val statement: StateFlow<StatementUi> = _statement.asStateFlow()

    private val _csvBusy = MutableStateFlow(false)
    val csvBusy: StateFlow<Boolean> = _csvBusy.asStateFlow()

    private val _csv = MutableSharedFlow<CsvFile>(extraBufferCapacity = 1)
    val csv: SharedFlow<CsvFile> = _csv.asSharedFlow()

    /** CSV waiting for the "Save as" document picker result. */
    private var pendingCsv: CsvFile? = null

    private var setupJob: Job? = null
    private var statementJob: Job? = null

    init {
        loadSetup()
    }

    fun loadSetup() {
        setupJob?.cancel()
        val previous = _setup.value.dataOrNull
        _setup.value = if (previous != null) UiState.Content(previous, refreshing = true) else UiState.Loading
        setupJob = viewModelScope.launch {
            val summary = async { repository.meSummary() }
            val months = async { repository.statementMonths() }
            val accountsResult = summary.await()
            val monthsResult = months.await()
            val error = (accountsResult as? ApiResult.Error) ?: (monthsResult as? ApiResult.Error)
            if (error != null) {
                if (previous != null) {
                    _setup.value = UiState.Content(previous)
                    if (!error.isSessionExpired) emit(PlanEvent.Message(error.message))
                } else {
                    _setup.value = UiState.Error(error.message)
                }
                return@launch
            }
            val accounts = accountsResult.getOrNull()?.accounts.orEmpty().filter { it.id != null }
            val monthList = monthsResult.getOrNull().orEmpty()
            if (accounts.isEmpty()) {
                _setup.value = UiState.Empty
                return@launch
            }
            if (accounts.none { it.id == _accountId.value }) _accountId.value = accounts.first().id
            if (_month.value == null || _month.value !in monthList) _month.value = monthList.firstOrNull()
            _setup.value = UiState.Content(StatementsSetup(accounts, monthList))
            when (val current = _statement.value) {
                is StatementUi.Loaded -> load(current.query)
                else -> if (!_rangeMode.value) loadMonth()
            }
        }
    }

    fun selectAccount(id: Long) {
        if (id == _accountId.value) return
        _accountId.value = id
        if (!_rangeMode.value) loadMonth() else _statement.value = StatementUi.Idle
    }

    fun selectMonth(month: String) {
        _month.value = month
        loadMonth()
    }

    fun setRangeMode(range: Boolean) {
        if (range == _rangeMode.value) return
        _rangeMode.value = range
        if (!range) loadMonth()
    }

    /** Loads the selected account's statement for the selected month. */
    fun loadMonth() {
        val account = _accountId.value ?: return
        val month = _month.value ?: return
        load(StatementQuery(account, month = month))
    }

    /** Custom range; the caller validates it first with [PlanRules.validateRange]. */
    fun loadRange(from: LocalDate, to: LocalDate) {
        val account = _accountId.value ?: return
        load(StatementQuery(account, from = from.toString(), to = to.toString()))
    }

    private fun load(query: StatementQuery) {
        statementJob?.cancel()
        _statement.value = StatementUi.Loading
        statementJob = viewModelScope.launch {
            _statement.value = when (val result = repository.statement(query.accountId, query.month, query.from, query.to)) {
                is ApiResult.Success -> StatementUi.Loaded(query, result.data)
                is ApiResult.Error -> if (result.isSessionExpired) StatementUi.Idle else StatementUi.Failed(result.message)
            }
        }
    }

    /** Downloads the CSV of the statement on screen (Accept: text/csv) and emits it for saving or sharing. */
    fun fetchCsv(purpose: CsvPurpose) {
        val loaded = _statement.value as? StatementUi.Loaded ?: return
        if (_csvBusy.value) return
        _csvBusy.value = true
        viewModelScope.launch {
            val query = loaded.query
            when (val result = repository.statementCsv(query.accountId, query.month, query.from, query.to)) {
                is ApiResult.Success -> {
                    val text = try {
                        withContext(Dispatchers.IO) { result.data.use { it.string() } }
                    } catch (e: IOException) {
                        null
                    }
                    if (text == null) {
                        emit(PlanEvent.Message(string(R.string.statements_csv_save_failed)))
                    } else {
                        val statement = loaded.statement
                        val file = CsvFile(
                            PlanRules.csvFileName(statement.maskedAccountNumber, statement.from, statement.to),
                            text, purpose, statement.periodLabel,
                        )
                        if (purpose == CsvPurpose.SAVE) pendingCsv = file
                        _csv.tryEmit(file)
                    }
                }
                is ApiResult.Error -> if (!result.isSessionExpired) emit(PlanEvent.Message(result.message))
            }
            _csvBusy.value = false
        }
    }

    /** Writes the pending CSV to the document the user picked (Storage Access Framework). */
    fun savePendingCsv(uri: Uri?) {
        val file = pendingCsv ?: return
        pendingCsv = null
        if (uri == null) return
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) {
                try {
                    getApplication<Application>().contentResolver.openOutputStream(uri)?.use {
                        it.write(file.text.toByteArray(Charsets.UTF_8))
                        true
                    } ?: false
                } catch (e: IOException) {
                    false
                } catch (e: SecurityException) {
                    false
                }
            }
            emit(PlanEvent.Message(string(if (ok) R.string.statements_csv_saved else R.string.statements_csv_save_failed)))
        }
    }
}
