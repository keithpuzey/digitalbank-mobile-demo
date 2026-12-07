package xyz.digitalbank.demo.ui.pay

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout
import com.google.android.material.datepicker.CalendarConstraints
import com.google.android.material.datepicker.CompositeDateValidator
import com.google.android.material.datepicker.DateValidatorPointBackward
import com.google.android.material.datepicker.DateValidatorPointForward
import com.google.android.material.datepicker.MaterialDatePicker
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.divider.MaterialDividerItemDecoration
import com.google.android.material.snackbar.Snackbar
import kotlinx.coroutines.flow.combine
import xyz.digitalbank.demo.R
import xyz.digitalbank.demo.data.model.Account
import xyz.digitalbank.demo.data.model.BillPaySummary
import xyz.digitalbank.demo.data.model.Payee
import xyz.digitalbank.demo.data.model.ScheduledPayment
import xyz.digitalbank.demo.databinding.FragmentBillPayBinding
import xyz.digitalbank.demo.ui.common.Dates
import xyz.digitalbank.demo.ui.common.EmptySpec
import xyz.digitalbank.demo.ui.common.MoneyFormat
import xyz.digitalbank.demo.ui.common.Nav
import xyz.digitalbank.demo.ui.common.StateView
import xyz.digitalbank.demo.ui.common.TitledScreen
import xyz.digitalbank.demo.ui.common.Tone
import xyz.digitalbank.demo.ui.common.UiState
import xyz.digitalbank.demo.ui.common.bind
import xyz.digitalbank.demo.ui.common.collectWhileStarted
import xyz.digitalbank.demo.ui.common.showPill
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/**
 * Bill Pay: summary tiles (GET billpay/summary) and the sections "Pay a bill" (POST billpay/payments),
 * "Scheduled" (cancel), "History" and "Payees" (add / delete).
 */
class BillPayFragment : Fragment(), TitledScreen {

    private var _binding: FragmentBillPayBinding? = null
    private val binding get() = _binding!!
    private val viewModel: BillPayViewModel by viewModels()

    private lateinit var formState: StateView
    private lateinit var scheduledState: StateView
    private lateinit var historyState: StateView
    private lateinit var payeesState: StateView
    private lateinit var scheduledAdapter: BillPayScheduledAdapter
    private lateinit var historyAdapter: BillPayHistoryAdapter
    private lateinit var payeesAdapter: BillPayPayeesAdapter

    override val screenTitle: CharSequence get() = getString(R.string.title_bill_pay)

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentBillPayBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        formState = StateView(binding.billPayFormState, binding.billPayFormContent)
        scheduledState = StateView(binding.billPayScheduledState, binding.billPayScheduledRefresh)
        historyState = StateView(binding.billPayHistoryState, binding.billPayHistoryRefresh)
        payeesState = StateView(binding.billPayPayeesState, binding.billPayPayeesRefresh)

        scheduledAdapter = BillPayScheduledAdapter(::confirmCancel)
        historyAdapter = BillPayHistoryAdapter()
        payeesAdapter = BillPayPayeesAdapter(::confirmDelete)
        setupList(binding.billPayScheduledList, scheduledAdapter)
        setupList(binding.billPayHistoryList, historyAdapter)
        setupList(binding.billPayPayeesList, payeesAdapter)
        setupRefresh(binding.billPayScheduledRefresh) { viewModel.loadScheduled() }
        setupRefresh(binding.billPayHistoryRefresh) { viewModel.loadHistory() }
        setupRefresh(binding.billPayPayeesRefresh) { viewModel.loadPayees() }

        binding.billPayTabs.setupSections(
            listOf(R.id.bill_pay_tab_pay, R.id.bill_pay_tab_scheduled, R.id.bill_pay_tab_history, R.id.bill_pay_tab_payees),
            viewModel.section.value,
            viewModel::selectSection,
        )

        binding.billPayAmount.doAfterTextChanged { viewModel.clearFieldError(PayField.AMOUNT) }
        binding.billPayMemo.doAfterTextChanged { viewModel.clearFieldError(PayField.MEMO) }
        binding.billPayDate.setOnClickListener { showDatePicker() }
        binding.billPayDateLayout.setEndIconOnClickListener { showDatePicker() }
        binding.billPaySubmit.setOnClickListener {
            viewModel.submit(binding.billPayAmount.text?.toString(), binding.billPayMemo.text?.toString())
        }
        binding.billPayResultNewPayment.setOnClickListener { newPayment() }
        binding.billPayResultViewScheduled.setOnClickListener {
            newPayment()
            viewModel.selectSection(BillPayViewModel.SECTION_SCHEDULED)
        }
        binding.billPayAddPayeeButton.setOnClickListener { openAddPayee() }
        datePicker()?.addOnPositiveButtonClickListener(::onDatePicked)

        collectWhileStarted(viewModel.section) { section ->
            binding.billPayTabs.selectSection(section)
            binding.billPayPaySection.isVisible = section == BillPayViewModel.SECTION_PAY
            binding.billPayScheduledSection.isVisible = section == BillPayViewModel.SECTION_SCHEDULED
            binding.billPayHistorySection.isVisible = section == BillPayViewModel.SECTION_HISTORY
            binding.billPayPayeesSection.isVisible = section == BillPayViewModel.SECTION_PAYEES
        }
        collectWhileStarted(combine(viewModel.summary, MoneyFormat.currency) { s, _ -> s }) { renderSummary(it.dataOrNull) }
        collectWhileStarted(
            combine(viewModel.payees, viewModel.accounts, viewModel.form, MoneyFormat.currency) { p, a, f, _ -> Triple(p, a, f) },
        ) { (payees, accounts, form) -> renderPayForm(payees, accounts, form) }
        collectWhileStarted(
            combine(viewModel.scheduled, viewModel.pending, MoneyFormat.currency) { s, p, _ -> s to p },
        ) { (state, pending) ->
            scheduledAdapter.pending = pending
            renderList(
                state, scheduledState, binding.billPayScheduledRefresh, scheduledAdapter, viewModel::loadScheduled,
                EmptySpec(
                    getString(R.string.bill_pay_scheduled_empty_title), getString(R.string.bill_pay_scheduled_empty_text),
                    R.drawable.ic_autorenew, Tone.INFO, getString(R.string.bill_pay_tab_pay),
                ) { viewModel.selectSection(BillPayViewModel.SECTION_PAY) },
            )
        }
        collectWhileStarted(combine(viewModel.history, MoneyFormat.currency) { h, _ -> h }) { state ->
            renderList(
                state, historyState, binding.billPayHistoryRefresh, historyAdapter, viewModel::loadHistory,
                EmptySpec(
                    getString(R.string.bill_pay_history_empty_title), getString(R.string.bill_pay_history_empty_text),
                    R.drawable.ic_receipt, Tone.PRIMARY,
                ),
            )
        }
        collectWhileStarted(combine(viewModel.payees, viewModel.pending, viewModel.categories) { p, d, c -> Triple(p, d, c) }) { (state, pending, categories) ->
            payeesAdapter.pending = pending
            payeesAdapter.categories = categories
            renderList(
                state, payeesState, binding.billPayPayeesRefresh, payeesAdapter, viewModel::loadPayees,
                EmptySpec(
                    getString(R.string.bill_pay_payees_empty_title), getString(R.string.bill_pay_payees_empty_text),
                    R.drawable.ic_receipt, Tone.INFO, getString(R.string.bill_pay_add_payee), ::openAddPayee,
                ),
            )
        }
        collectWhileStarted(viewModel.events) { event ->
            if (event == BillPayViewModel.EVENT_PAID) {
                Nav.refreshNotificationBadge(activity)
            } else {
                Snackbar.make(binding.root, event, Snackbar.LENGTH_LONG).show()
            }
        }
    }

    private fun setupList(list: RecyclerView, adapter: RecyclerView.Adapter<*>) {
        list.layoutManager = LinearLayoutManager(requireContext())
        list.adapter = adapter
        list.addItemDecoration(
            MaterialDividerItemDecoration(requireContext(), LinearLayoutManager.VERTICAL).apply {
                dividerColor = ContextCompat.getColor(requireContext(), R.color.db_outline)
                isLastItemDecorated = false
            },
        )
    }

    private fun setupRefresh(refresh: SwipeRefreshLayout, load: () -> Unit) {
        refresh.setOnRefreshListener {
            load()
            viewModel.loadSummary()
        }
    }

    private fun <T> renderList(
        state: UiState<List<T>>,
        stateView: StateView,
        refresh: SwipeRefreshLayout,
        adapter: androidx.recyclerview.widget.ListAdapter<T, *>,
        retry: () -> Unit,
        empty: EmptySpec,
    ) {
        refresh.isRefreshing = state is UiState.Content && state.refreshing
        stateView.render(state, empty, retry) { list -> adapter.submitList(list) { adapter.notifyItemRangeChanged(0, adapter.itemCount) } }
        if (state is UiState.Empty) adapter.submitList(emptyList())
    }

    private fun renderSummary(summary: BillPaySummary?) {
        val none = getString(R.string.bill_pay_summary_none)
        binding.billPaySummaryScheduled.bind(
            getString(R.string.bill_pay_summary_scheduled),
            summary?.activeCount?.toString() ?: none,
            R.drawable.ic_autorenew, Tone.INFO,
        )
        binding.billPaySummaryDue.bind(
            getString(R.string.bill_pay_summary_due),
            summary?.dueNext30Days?.let { MoneyFormat.format(it) } ?: none,
            R.drawable.ic_receipt, Tone.WARNING,
        )
        binding.billPaySummaryPaid.bind(
            getString(R.string.bill_pay_summary_paid),
            summary?.paidThisMonth?.let { MoneyFormat.format(it) } ?: none,
            R.drawable.ic_check, Tone.SUCCESS,
        )
    }

    private fun renderPayForm(payees: UiState<List<Payee>>, accounts: UiState<List<Account>>, form: BillPayViewModel.PayForm) {
        when {
            payees is UiState.Error -> formState.showError(payees.message, viewModel::loadForm)
            accounts is UiState.Error -> formState.showError(accounts.message, viewModel::loadForm)
            payees is UiState.Loading || accounts is UiState.Loading -> formState.showLoading()
            payees is UiState.Empty && form.result == null -> formState.showEmpty(
                EmptySpec(
                    getString(R.string.bill_pay_no_payees_title), getString(R.string.bill_pay_no_payees_text),
                    R.drawable.ic_receipt, Tone.INFO, getString(R.string.bill_pay_add_payee), ::openAddPayee,
                ),
            )
            else -> formState.showContent()
        }
        val payeeList = payees.dataOrNull.orEmpty()
        val accountList = accounts.dataOrNull.orEmpty()

        binding.billPayForm.isVisible = form.result == null
        binding.billPayResult.isVisible = form.result != null

        binding.billPayPayee.bindChoices(payeeList.map { payeeLabel(it) }, payeeList.indexOfFirst { it.id == form.payeeId }) { index ->
            viewModel.selectPayee(payeeList[index].id)
        }
        binding.billPayFromAccount.bindChoices(accountList.map { it.pickerLabel() }, accountList.indexOfFirst { it.id == form.fromAccountId }) { index ->
            viewModel.selectFromAccount(accountList[index].id)
        }
        binding.billPayFromAccountLayout.helperText = if (accounts is UiState.Empty) getString(R.string.bill_pay_no_checking) else null
        val frequencies = BillPayRules.FREQUENCIES
        binding.billPayFrequency.bindChoices(
            frequencies.map { BillPayLabels.frequency(requireContext(), it) },
            frequencies.indexOf(form.frequency),
        ) { index -> viewModel.selectFrequency(frequencies[index]) }
        binding.billPayDate.setText(
            if (form.date == LocalDate.now()) getString(R.string.bill_pay_date_today, Dates.formatDate(Dates.toApi(form.date)))
            else Dates.formatDate(Dates.toApi(form.date)),
        )
        binding.billPayAmountLayout.prefixText = MoneyFormat.current.symbol

        binding.billPayPayeeLayout.showFieldError(form.fieldErrors[PayField.PAYEE])
        binding.billPayFromAccountLayout.showFieldError(form.fieldErrors[PayField.FROM_ACCOUNT])
        binding.billPayAmountLayout.showFieldError(form.fieldErrors[PayField.AMOUNT])
        binding.billPayDateLayout.showFieldError(form.fieldErrors[PayField.DATE])
        binding.billPayFrequencyLayout.showFieldError(form.fieldErrors[PayField.FREQUENCY])
        binding.billPayMemoLayout.showFieldError(form.fieldErrors[PayField.MEMO])
        binding.billPayFormError.textOrGone(form.error)

        binding.billPaySubmit.text = getString(if (form.isPayNow) R.string.bill_pay_pay_now else R.string.bill_pay_schedule)
        binding.billPaySubmit.isEnabled = !form.busy && payeeList.isNotEmpty() && accountList.isNotEmpty()
        binding.billPayProgress.isVisible = form.busy

        form.result?.let { renderResult(it) }
    }

    private fun renderResult(result: ScheduledPayment) {
        val status = result.status?.uppercase()
        val paidNow = (result.paymentsMade ?: 0) > 0
        val (tone, icon, title) = when {
            status == "FAILED" -> Triple(Tone.DANGER, R.drawable.ic_error_outline, getString(R.string.bill_pay_result_failed, result.payeeName.orEmpty()))
            status == "COMPLETED" || paidNow -> Triple(Tone.SUCCESS, R.drawable.ic_check, getString(R.string.bill_pay_result_paid, result.payeeName.orEmpty()))
            else -> Triple(Tone.INFO, R.drawable.ic_autorenew, getString(R.string.bill_pay_result_scheduled, result.payeeName.orEmpty()))
        }
        binding.billPayResultIcon.setImageResource(icon)
        tone.applyBubble(binding.billPayResultIcon)
        binding.billPayResultTitle.text = title
        binding.billPayResultAmount.text = MoneyFormat.format(result.amount)
        binding.billPayResultStatus.showPill(BillPayLabels.status(requireContext(), result.status), result.status)
        val next = result.nextPaymentDate?.takeIf { status == "ACTIVE" }?.let { getString(R.string.bill_pay_next_payment, Dates.formatDate(it)) }
        binding.billPayResultMessage.textOrGone(listOfNotNull(result.lastResult, next).joinToString("\n"))
    }

    private fun payeeLabel(payee: Payee): String =
        listOfNotNull(payee.name, payee.maskedReference?.let { "($it)" }).joinToString(" ")

    private fun newPayment() {
        binding.billPayAmount.text = null
        binding.billPayMemo.text = null
        viewModel.newPayment()
    }

    private fun openAddPayee() {
        if (childFragmentManager.findFragmentByTag(BillPayAddPayeeSheet.TAG) != null || childFragmentManager.isStateSaved) return
        viewModel.openPayeeForm()
        BillPayAddPayeeSheet().show(childFragmentManager, BillPayAddPayeeSheet.TAG)
    }

    private fun confirmCancel(payment: ScheduledPayment) {
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.bill_pay_cancel_title)
            .setMessage(getString(R.string.bill_pay_cancel_message, MoneyFormat.format(payment.amount), payment.payeeName.orEmpty()))
            .setNegativeButton(R.string.bill_pay_keep, null)
            .setPositiveButton(R.string.bill_pay_cancel_payment) { _, _ -> viewModel.cancelPayment(payment) }
            .show()
    }

    private fun confirmDelete(payee: Payee) {
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.bill_pay_delete_payee_title)
            .setMessage(getString(R.string.bill_pay_delete_payee_message, payee.name.orEmpty()))
            .setNegativeButton(R.string.action_cancel, null)
            .setPositiveButton(R.string.action_delete) { _, _ -> viewModel.deletePayee(payee) }
            .show()
    }

    // ---- Date picker (today … today + 365 days); dates are UTC midnight millis ----

    @Suppress("UNCHECKED_CAST")
    private fun datePicker(): MaterialDatePicker<Long>? =
        childFragmentManager.findFragmentByTag(DATE_PICKER_TAG) as? MaterialDatePicker<Long>

    private fun showDatePicker() {
        if (datePicker() != null || childFragmentManager.isStateSaved) return
        val today = LocalDate.now()
        val start = today.toUtcMillis()
        val end = today.plusDays(PayValidation.MAX_SCHEDULE_DAYS).toUtcMillis()
        val selected = viewModel.form.value.date.toUtcMillis()
        val constraints = CalendarConstraints.Builder()
            .setStart(start)
            .setEnd(end)
            .setOpenAt(selected)
            .setValidator(CompositeDateValidator.allOf(listOf(DateValidatorPointForward.from(start), DateValidatorPointBackward.before(end))))
            .build()
        val picker = MaterialDatePicker.Builder.datePicker()
            .setTitleText(R.string.bill_pay_date)
            .setSelection(selected)
            .setCalendarConstraints(constraints)
            .build()
        picker.addOnPositiveButtonClickListener(::onDatePicked)
        picker.show(childFragmentManager, DATE_PICKER_TAG)
    }

    private fun onDatePicked(millis: Long?) {
        millis ?: return
        viewModel.selectDate(Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate())
    }

    private fun LocalDate.toUtcMillis(): Long = atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    companion object {
        private const val DATE_PICKER_TAG = "bill_pay_date_picker"
    }
}
