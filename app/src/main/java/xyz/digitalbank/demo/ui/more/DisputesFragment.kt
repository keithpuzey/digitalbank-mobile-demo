package xyz.digitalbank.demo.ui.more

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import androidx.activity.OnBackPressedCallback
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.radiobutton.MaterialRadioButton
import com.google.android.material.snackbar.Snackbar
import xyz.digitalbank.demo.R
import xyz.digitalbank.demo.data.model.Dispute
import xyz.digitalbank.demo.data.model.TransactionSummary
import xyz.digitalbank.demo.databinding.FragmentDisputesBinding
import xyz.digitalbank.demo.ui.common.Dates
import xyz.digitalbank.demo.ui.common.EmptySpec
import xyz.digitalbank.demo.ui.common.MoneyFormat
import xyz.digitalbank.demo.ui.common.Nav
import xyz.digitalbank.demo.ui.common.StateView
import xyz.digitalbank.demo.ui.common.TitledScreen
import xyz.digitalbank.demo.ui.common.Tone
import xyz.digitalbank.demo.ui.common.UiState
import xyz.digitalbank.demo.ui.common.collectWhileStarted

/**
 * Transaction disputes: list (GET api/v1/disputes) with withdraw, and the "Dispute a transaction" form.
 * Opened with argument [ARG_TRANSACTION_ID] (Long) it goes straight to the form with that transaction preselected.
 */
class DisputesFragment : Fragment(), TitledScreen {

    private var _binding: FragmentDisputesBinding? = null
    private val binding get() = _binding!!
    private val viewModel: DisputesViewModel by viewModels()
    private lateinit var listState: StateView
    private lateinit var formState: StateView
    private lateinit var adapter: DisputesAdapter

    private var eligible: List<TransactionSummary> = emptyList()
    private var boundReasons: Map<String, String>? = null

    private val backToList = object : OnBackPressedCallback(false) {
        override fun handleOnBackPressed() = viewModel.closeForm()
    }

    override val screenTitle: CharSequence get() = getString(R.string.title_disputes)

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentDisputesBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        @Suppress("DEPRECATION")
        val transactionId = DisputeRules.transactionIdArg(arguments?.get(ARG_TRANSACTION_ID))
        viewModel.start(transactionId)
        requireActivity().onBackPressedDispatcher.addCallback(viewLifecycleOwner, backToList)
        boundReasons = null

        listState = StateView(binding.disputesState, binding.disputesRefresh)
        formState = StateView(binding.disputesFormState, binding.disputesFormContent)
        adapter = DisputesAdapter(onWithdraw = ::confirmWithdraw)
        binding.disputesList.layoutManager = LinearLayoutManager(requireContext())
        binding.disputesList.adapter = adapter

        binding.disputesRefresh.setOnRefreshListener { viewModel.load() }
        binding.disputesFormPane.setOnRefreshListener { viewModel.loadForm() }
        binding.disputesNewButton.setOnClickListener { viewModel.openForm() }
        binding.disputesCancel.setOnClickListener { viewModel.closeForm() }
        binding.disputesSuccessDismiss.setOnClickListener { viewModel.dismissSuccess() }
        binding.disputesSubmit.setOnClickListener { submit() }
        binding.disputesTransaction.setOnItemClickListener { _, _, position, _ ->
            binding.disputesTransactionLayout.error = null
            viewModel.selectTransaction(eligible.getOrNull(position)?.id)
        }
        binding.disputesDetails.doAfterTextChanged { binding.disputesDetailsLayout.error = null }

        collectWhileStarted(viewModel.disputes) { renderList(it) }
        collectWhileStarted(viewModel.withdrawing) { adapter.withdrawing = it }
        collectWhileStarted(viewModel.formOpen) { open ->
            binding.disputesListPane.isVisible = !open
            binding.disputesFormPane.isVisible = open
            backToList.isEnabled = open
            if (open) binding.disputesFormScroll.scrollTo(0, 0)
        }
        collectWhileStarted(viewModel.form) { renderForm(it) }
        collectWhileStarted(viewModel.selectedTransactionId) { renderSelectedTransaction() }
        collectWhileStarted(viewModel.selectedReason) { reason ->
            syncReasonSelection(reason)
            binding.disputesDetailsLayout.helperText = getString(
                if (DisputeRules.requiresDetails(reason)) R.string.disputes_details_helper_required else R.string.disputes_details_helper_optional,
            )
        }
        collectWhileStarted(viewModel.notEligible) { notEligible ->
            binding.disputesFormMessageCard.isVisible = notEligible || noEligibleTransactions()
            binding.disputesFormMessage.text = getString(if (notEligible) R.string.disputes_not_eligible else R.string.disputes_no_eligible)
        }
        collectWhileStarted(viewModel.submitting) { submitting ->
            binding.disputesSubmit.isEnabled = !submitting
            binding.disputesCancel.isEnabled = !submitting
        }
        collectWhileStarted(viewModel.formError) { error ->
            binding.disputesFormError.text = error
            binding.disputesFormError.isVisible = !error.isNullOrBlank()
        }
        collectWhileStarted(viewModel.submittedFor) { description ->
            binding.disputesSuccess.isVisible = description != null
            binding.disputesSuccessMessage.text = description?.let { getString(R.string.disputes_submitted, it) }
        }
        collectWhileStarted(MoneyFormat.currency) {
            adapter.notifyDataSetChanged()
            bindTransactionAdapter()
        }
        collectWhileStarted(viewModel.events) { event ->
            when (event) {
                is DisputesEvent.Message -> Snackbar.make(binding.root, event.text, Snackbar.LENGTH_LONG).show()
                DisputesEvent.Withdrawn -> Snackbar.make(binding.root, R.string.disputes_withdrawn, Snackbar.LENGTH_SHORT).show()
                DisputesEvent.Submitted -> {
                    binding.disputesDetails.text = null
                    Nav.refreshNotificationBadge(activity)
                }
            }
        }
    }

    private fun renderList(state: UiState<List<Dispute>>) {
        binding.disputesRefresh.isRefreshing = state is UiState.Content && state.refreshing
        listState.render(
            state,
            empty = EmptySpec(
                title = getString(R.string.disputes_empty_title),
                text = getString(R.string.disputes_empty_text),
                icon = R.drawable.ic_report_problem,
                tone = Tone.PRIMARY,
                actionText = getString(R.string.disputes_new_button),
                onAction = { viewModel.openForm() },
            ),
            onRetry = viewModel::load,
        ) { adapter.submitList(it) }
        if (state is UiState.Empty) adapter.submitList(emptyList())
    }

    private fun renderForm(state: UiState<DisputeFormData>) {
        binding.disputesFormPane.isRefreshing = state is UiState.Content && state.refreshing
        formState.render(state, EmptySpec(getString(R.string.disputes_form_title)), onRetry = viewModel::loadForm) { data ->
            eligible = data.eligible
            bindTransactionAdapter()
            renderSelectedTransaction()
            bindReasons(data.reasons)
        }
        binding.disputesFormMessageCard.isVisible = viewModel.notEligible.value || noEligibleTransactions()
        binding.disputesFormMessage.text =
            getString(if (viewModel.notEligible.value) R.string.disputes_not_eligible else R.string.disputes_no_eligible)
    }

    private fun noEligibleTransactions(): Boolean {
        val data = viewModel.form.value
        return data is UiState.Content && data.data.eligible.isEmpty()
    }

    private fun transactionLabel(txn: TransactionSummary): String = listOfNotNull(
        txn.transactionDate?.let { Dates.formatShortDate(it) },
        txn.description,
        txn.amount?.let { MoneyFormat.format(it) },
        txn.accountName,
    ).joinToString(" · ")

    private fun bindTransactionAdapter() {
        val binding = _binding ?: return
        binding.disputesTransaction.setAdapter(
            ArrayAdapter(requireContext(), android.R.layout.simple_list_item_1, eligible.map(::transactionLabel)),
        )
        binding.disputesTransactionLayout.isEnabled = eligible.isNotEmpty()
        renderSelectedTransaction()
    }

    private fun renderSelectedTransaction() {
        val binding = _binding ?: return
        val selected = eligible.firstOrNull { it.id != null && it.id == viewModel.selectedTransactionId.value }
        binding.disputesTransaction.setText(selected?.let(::transactionLabel).orEmpty(), false)
        binding.disputesTransaction.contentDescription = selected?.let(::transactionLabel) ?: getString(R.string.disputes_transaction)
    }

    private fun bindReasons(reasons: Map<String, String>) {
        if (boundReasons == reasons) return
        boundReasons = reasons
        val group = binding.disputesReasonGroup
        group.setOnCheckedChangeListener(null)
        group.removeAllViews()
        reasons.forEach { (code, label) ->
            group.addView(
                MaterialRadioButton(requireContext()).apply {
                    id = View.generateViewId()
                    text = label
                    tag = code
                    contentDescription = label
                    minHeight = resources.getDimensionPixelSize(R.dimen.row_height)
                },
            )
        }
        syncReasonSelection(viewModel.selectedReason.value)
    }

    private fun syncReasonSelection(reason: String?) {
        val group = _binding?.disputesReasonGroup ?: return
        group.setOnCheckedChangeListener(null)
        val target = (0 until group.childCount).map { group.getChildAt(it) }.firstOrNull { it.tag == reason }
        if (target == null) group.clearCheck() else group.check(target.id)
        group.setOnCheckedChangeListener { g, checkedId ->
            binding.disputesReasonError.isVisible = false
            viewModel.selectReason(g.findViewById<View>(checkedId)?.tag as? String)
        }
    }

    private fun submit() {
        val transactionId = viewModel.selectedTransactionId.value
        val reason = viewModel.selectedReason.value
        val details = binding.disputesDetails.text?.toString()
        var valid = true
        if (transactionId == null) {
            binding.disputesTransactionLayout.error = getString(R.string.disputes_error_transaction)
            valid = false
        }
        if (reason == null) {
            binding.disputesReasonError.isVisible = true
            valid = false
        }
        when (DisputeRules.checkDetails(reason, details)) {
            DisputeRules.DetailsCheck.REQUIRED -> {
                binding.disputesDetailsLayout.error = getString(R.string.disputes_error_details_required)
                valid = false
            }
            DisputeRules.DetailsCheck.TOO_LONG -> {
                binding.disputesDetailsLayout.error = getString(R.string.disputes_error_details_long, DisputeRules.DETAILS_MAX)
                valid = false
            }
            DisputeRules.DetailsCheck.OK -> binding.disputesDetailsLayout.error = null
        }
        if (!valid || transactionId == null || reason == null) return
        viewModel.submit(transactionId, reason, details)
    }

    private fun confirmWithdraw(dispute: Dispute) {
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.disputes_withdraw_title)
            .setMessage(
                getString(
                    R.string.disputes_withdraw_message,
                    dispute.transactionDescription.orEmpty(),
                    MoneyFormat.format(dispute.amount?.abs()),
                ),
            )
            .setNegativeButton(R.string.action_cancel, null)
            .setPositiveButton(R.string.disputes_withdraw_confirm) { _, _ -> viewModel.withdraw(dispute) }
            .show()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    companion object {
        /** Long: open the form with this transaction preselected (Recurring Charges, notifications). */
        const val ARG_TRANSACTION_ID = "transactionId"
    }
}
