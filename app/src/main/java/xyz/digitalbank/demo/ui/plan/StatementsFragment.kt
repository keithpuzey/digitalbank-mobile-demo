package xyz.digitalbank.demo.ui.plan

import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.divider.MaterialDividerItemDecoration
import xyz.digitalbank.demo.R
import xyz.digitalbank.demo.data.model.Statement
import xyz.digitalbank.demo.data.model.StatementLine
import xyz.digitalbank.demo.databinding.FragmentStatementsBinding
import xyz.digitalbank.demo.databinding.StatementsTxnItemBinding
import xyz.digitalbank.demo.ui.common.Dates
import xyz.digitalbank.demo.ui.common.EmptySpec
import xyz.digitalbank.demo.ui.common.MoneyFormat
import xyz.digitalbank.demo.ui.common.StateView
import xyz.digitalbank.demo.ui.common.TitledScreen
import xyz.digitalbank.demo.ui.common.Tone
import xyz.digitalbank.demo.ui.common.UiState
import xyz.digitalbank.demo.ui.common.collectWhileStarted
import java.math.BigDecimal

/**
 * Account statements: account + month (or custom from/to, max 366 days) → summary and transactions.
 * CSV: "Download CSV" saves via the Storage Access Framework (no FileProvider needed); "Share" sends the CSV
 * text through the share sheet (text/csv, EXTRA_TEXT).
 */
class StatementsFragment : Fragment(), TitledScreen {

    private var _binding: FragmentStatementsBinding? = null
    private val binding get() = _binding!!
    private val viewModel: StatementsViewModel by viewModels()
    private lateinit var stateView: StateView
    private val adapter = StatementLinesAdapter()

    private val createDocument = registerForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        viewModel.savePendingCsv(uri)
    }

    override val screenTitle: CharSequence get() = getString(R.string.title_statements)

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentStatementsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        stateView = StateView(binding.statementsState, binding.statementsContent)
        binding.statementsTransactions.layoutManager = LinearLayoutManager(requireContext())
        binding.statementsTransactions.adapter = adapter
        binding.statementsTransactions.addItemDecoration(
            MaterialDividerItemDecoration(requireContext(), LinearLayoutManager.VERTICAL).apply {
                dividerColor = ContextCompat.getColor(requireContext(), R.color.db_outline)
                isLastItemDecorated = false
            },
        )
        binding.statementsRefresh.setOnRefreshListener { viewModel.loadSetup() }
        binding.statementsPeriodMode.addOnButtonCheckedListener { _, checkedId, isChecked ->
            if (isChecked) viewModel.setRangeMode(checkedId == R.id.statements_mode_range)
        }
        binding.statementsFromLayout.setEndIconOnClickListener {
            pickDate(binding.statementsFromLayout, futureOnly = false, tag = "statements_from_picker")
        }
        binding.statementsToLayout.setEndIconOnClickListener {
            pickDate(binding.statementsToLayout, futureOnly = false, tag = "statements_to_picker")
        }
        binding.statementsViewButton.setOnClickListener { viewStatement() }
        binding.statementsDownloadCsv.setOnClickListener { viewModel.fetchCsv(CsvPurpose.SAVE) }
        binding.statementsShare.setOnClickListener { viewModel.fetchCsv(CsvPurpose.SHARE) }

        collectWhileStarted(viewModel.setup) { renderSetup(it) }
        collectWhileStarted(viewModel.accountId) { bindAccounts() }
        collectWhileStarted(viewModel.month) { bindMonths() }
        collectWhileStarted(viewModel.rangeMode) { range ->
            binding.statementsPeriodMode.check(if (range) R.id.statements_mode_range else R.id.statements_mode_month)
            binding.statementsMonthLayout.isVisible = !range
            binding.statementsRangeGroup.isVisible = range
        }
        collectWhileStarted(viewModel.statement) { renderStatement(it) }
        collectWhileStarted(viewModel.csvBusy) { busy ->
            val loaded = viewModel.statement.value is StatementUi.Loaded
            binding.statementsDownloadCsv.isEnabled = !busy && loaded
            binding.statementsShare.isEnabled = !busy && loaded
        }
        collectWhileStarted(viewModel.csv) { onCsv(it) }
        collectWhileStarted(viewModel.events) { if (it is PlanEvent.Message) snackbar(it.text) }
        collectWhileStarted(MoneyFormat.currency) {
            bindAccounts()
            (viewModel.statement.value as? StatementUi.Loaded)?.let { bindStatement(it.statement) }
        }
    }

    private fun renderSetup(state: UiState<StatementsSetup>) {
        binding.statementsRefresh.isRefreshing = state is UiState.Content && state.refreshing
        stateView.render(
            state,
            empty = EmptySpec(getString(R.string.statements_no_accounts), icon = R.drawable.ic_description, tone = Tone.PRIMARY),
            onRetry = viewModel::loadSetup,
        ) {
            bindAccounts()
            bindMonths()
        }
    }

    private fun bindAccounts() {
        val accounts = viewModel.setup.value.dataOrNull?.accounts.orEmpty()
        binding.statementsAccount.setOptions(
            accounts.map { accountLabel(requireContext(), it) },
            accounts.indexOfFirst { it.id == viewModel.accountId.value },
        ) { index ->
            accounts[index].id?.let(viewModel::selectAccount)
            binding.statementsAccountLayout.setErrorOrNull(null)
        }
    }

    private fun bindMonths() {
        val months = viewModel.setup.value.dataOrNull?.months.orEmpty()
        binding.statementsMonth.setOptions(months.map { Dates.formatMonth(it, long = true) }, months.indexOf(viewModel.month.value)) { index ->
            binding.statementsMonthLayout.setErrorOrNull(null)
            viewModel.selectMonth(months[index])
        }
    }

    /** Validates the inputs, then loads the statement (month or custom range). */
    private fun viewStatement() {
        binding.statementsError.isVisible = false
        if (viewModel.accountId.value == null) {
            binding.statementsAccountLayout.setErrorOrNull(getString(R.string.statements_error_account))
            return
        }
        if (!viewModel.rangeMode.value) {
            if (viewModel.month.value == null) {
                binding.statementsMonthLayout.setErrorOrNull(getString(R.string.statements_error_month))
            } else {
                viewModel.loadMonth()
            }
            return
        }
        val fromText = binding.statementsFrom.text?.toString()
        val toText = binding.statementsTo.text?.toString()
        val from = PlanRules.parseDate(fromText)
        val to = PlanRules.parseDate(toText)
        binding.statementsFromLayout.setErrorOrNull(dateError(fromText, from))
        binding.statementsToLayout.setErrorOrNull(dateError(toText, to))
        if (from == null || to == null) return
        val rangeError = when (PlanRules.validateRange(from, to)) {
            FieldError.ORDER -> getString(R.string.statements_error_order)
            FieldError.RANGE_TOO_LONG -> getString(R.string.statements_error_too_long)
            else -> null
        }
        if (rangeError != null) {
            showInlineError(rangeError)
            return
        }
        viewModel.loadRange(from, to)
    }

    private fun dateError(text: String?, parsed: java.time.LocalDate?): String? = when {
        text.isNullOrBlank() -> getString(R.string.statements_error_date_required)
        parsed == null -> getString(R.string.statements_error_date_format)
        else -> null
    }

    private fun showInlineError(message: String?) {
        binding.statementsError.text = message
        binding.statementsError.isVisible = !message.isNullOrBlank()
    }

    private fun renderStatement(state: StatementUi) {
        binding.statementsProgress.isVisible = state is StatementUi.Loading
        binding.statementsViewButton.isEnabled = state !is StatementUi.Loading
        binding.statementsResult.isVisible = state is StatementUi.Loaded
        val busy = viewModel.csvBusy.value
        binding.statementsDownloadCsv.isEnabled = !busy && state is StatementUi.Loaded
        binding.statementsShare.isEnabled = !busy && state is StatementUi.Loaded
        when (state) {
            is StatementUi.Loaded -> {
                showInlineError(null)
                bindStatement(state.statement)
            }
            is StatementUi.Failed -> showInlineError(state.message)
            StatementUi.Loading -> showInlineError(null)
            StatementUi.Idle -> Unit
        }
    }

    private fun bindStatement(statement: Statement) {
        val credits = statement.creditCount ?: 0
        val debits = statement.debitCount ?: 0
        binding.statementsAccountName.text = statement.accountName
        binding.statementsAccountNumber.text = statement.maskedAccountNumber
        binding.statementsPeriod.text = statement.periodLabel
            ?: listOf(Dates.formatDate(statement.from), Dates.formatDate(statement.to)).joinToString(" – ")
        binding.statementsOpening.text = MoneyFormat.format(statement.openingBalance ?: BigDecimal.ZERO)
        binding.statementsCredits.text = MoneyFormat.formatSigned((statement.totalCredits ?: BigDecimal.ZERO).abs())
        binding.statementsCreditsCount.text = resources.getQuantityString(R.plurals.statements_count, credits, credits)
        binding.statementsDebits.text = MoneyFormat.format((statement.totalDebits ?: BigDecimal.ZERO).abs().negate())
        binding.statementsDebitsCount.text = resources.getQuantityString(R.plurals.statements_count, debits, debits)
        binding.statementsClosing.text = MoneyFormat.format(statement.closingBalance ?: BigDecimal.ZERO)
        val lines = statement.transactions.orEmpty()
        adapter.submitList(lines)
        adapter.notifyDataSetChanged()
        binding.statementsTransactions.isVisible = lines.isNotEmpty()
        binding.statementsTransactionsEmpty.isVisible = lines.isEmpty()
    }

    private fun onCsv(file: CsvFile) {
        when (file.purpose) {
            CsvPurpose.SAVE -> try {
                createDocument.launch(file.fileName)
            } catch (e: ActivityNotFoundException) {
                viewModel.savePendingCsv(null)
                share(file)
            }
            CsvPurpose.SHARE -> share(file)
        }
    }

    /** No FileProvider is declared for the app, so the CSV is shared as text (text/csv). */
    private fun share(file: CsvFile) {
        val subject = getString(R.string.statements_share_subject, file.periodLabel ?: file.fileName)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/csv"
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_TITLE, file.fileName)
            putExtra(Intent.EXTRA_TEXT, file.text)
        }
        try {
            startActivity(Intent.createChooser(intent, getString(R.string.statements_share_chooser)))
        } catch (e: ActivityNotFoundException) {
            snackbar(getString(R.string.statements_csv_save_failed))
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}

/** Statement transactions, oldest first (as returned by the API). */
class StatementLinesAdapter : ListAdapter<StatementLine, StatementLinesAdapter.Holder>(Diff) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder =
        Holder(StatementsTxnItemBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: Holder, position: Int) = holder.bind(getItem(position))

    class Holder(private val binding: StatementsTxnItemBinding) : RecyclerView.ViewHolder(binding.root) {
        fun bind(line: StatementLine) {
            val context = binding.root.context
            val amount = line.amount ?: BigDecimal.ZERO
            binding.statementsTxnDescription.text = line.description
            binding.statementsTxnDate.text = Dates.formatDate(line.date)
            val type = listOfNotNull(line.type?.takeIf { it.isNotBlank() }, line.category?.takeIf { it.isNotBlank() }).joinToString(" · ")
            binding.statementsTxnType.text = type
            binding.statementsTxnType.isVisible = type.isNotEmpty()
            binding.statementsTxnAmount.text = MoneyFormat.formatSigned(amount)
            binding.statementsTxnAmount.setTextColor(
                ContextCompat.getColor(context, if (amount.signum() > 0) R.color.amount_positive else R.color.amount_negative),
            )
            binding.statementsTxnBalance.text = MoneyFormat.format(line.balance)
            binding.root.contentDescription = context.getString(
                R.string.statements_txn_description, binding.statementsTxnDate.text, line.description.orEmpty(),
                binding.statementsTxnAmount.text, binding.statementsTxnBalance.text,
            )
        }
    }

    private object Diff : DiffUtil.ItemCallback<StatementLine>() {
        override fun areItemsTheSame(oldItem: StatementLine, newItem: StatementLine) =
            oldItem.transactionNumber == newItem.transactionNumber && oldItem.date == newItem.date
        override fun areContentsTheSame(oldItem: StatementLine, newItem: StatementLine) = oldItem == newItem
    }
}
