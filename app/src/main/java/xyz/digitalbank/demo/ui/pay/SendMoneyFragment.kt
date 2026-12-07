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
import com.google.android.material.divider.MaterialDividerItemDecoration
import com.google.android.material.snackbar.Snackbar
import kotlinx.coroutines.flow.combine
import xyz.digitalbank.demo.R
import xyz.digitalbank.demo.data.model.P2pLimits
import xyz.digitalbank.demo.data.model.P2pPayment
import xyz.digitalbank.demo.databinding.FragmentSendMoneyBinding
import xyz.digitalbank.demo.ui.common.EmptySpec
import xyz.digitalbank.demo.ui.common.MoneyFormat
import xyz.digitalbank.demo.ui.common.Nav
import xyz.digitalbank.demo.ui.common.StateView
import xyz.digitalbank.demo.ui.common.TitledScreen
import xyz.digitalbank.demo.ui.common.Tone
import xyz.digitalbank.demo.ui.common.UiState
import xyz.digitalbank.demo.ui.common.collectWhileStarted

/**
 * Send Money (P2P). "Send": limits, form → review (POST p2p/preview) → send (POST p2p, one Idempotency-Key per
 * review) → success. "History": GET p2p, tap → detail sheet. Opens on History with [Nav.ARG_SECTION] = history.
 */
class SendMoneyFragment : Fragment(), TitledScreen {

    private var _binding: FragmentSendMoneyBinding? = null
    private val binding get() = _binding!!
    private val viewModel: SendMoneyViewModel by viewModels()
    private lateinit var sendState: StateView
    private lateinit var historyState: StateView
    private lateinit var adapter: SendMoneyHistoryAdapter

    override val screenTitle: CharSequence get() = getString(R.string.title_send_money)

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentSendMoneyBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        sendState = StateView(binding.sendMoneySendState, binding.sendMoneySendContent)
        historyState = StateView(binding.sendMoneyHistoryState, binding.sendMoneyHistoryRefresh)

        adapter = SendMoneyHistoryAdapter(viewModel::openDetail)
        binding.sendMoneyHistoryList.layoutManager = LinearLayoutManager(requireContext())
        binding.sendMoneyHistoryList.adapter = adapter
        binding.sendMoneyHistoryList.addItemDecoration(
            MaterialDividerItemDecoration(requireContext(), LinearLayoutManager.VERTICAL).apply {
                dividerColor = ContextCompat.getColor(requireContext(), R.color.db_outline)
                isLastItemDecorated = false
            },
        )
        binding.sendMoneyHistoryRefresh.setOnRefreshListener { viewModel.loadHistory() }

        binding.sendMoneyTabs.setupSections(
            listOf(R.id.send_money_tab_send, R.id.send_money_tab_history),
            viewModel.section.value,
            viewModel::selectSection,
        )

        binding.sendMoneyRecipient.doAfterTextChanged { viewModel.clearFieldError(PayField.RECIPIENT) }
        binding.sendMoneyAmount.doAfterTextChanged { viewModel.clearFieldError(PayField.AMOUNT) }
        binding.sendMoneyMemo.doAfterTextChanged { viewModel.clearFieldError(PayField.MEMO) }
        binding.sendMoneyReviewButton.setOnClickListener {
            viewModel.review(
                binding.sendMoneyRecipient.text?.toString(),
                binding.sendMoneyAmount.text?.toString(),
                binding.sendMoneyMemo.text?.toString(),
            )
        }
        binding.sendMoneyConfirmButton.setOnClickListener { viewModel.confirm() }
        binding.sendMoneyEditButton.setOnClickListener { viewModel.edit() }
        binding.sendMoneySendAnother.setOnClickListener { startOver() }
        binding.sendMoneyViewHistory.setOnClickListener {
            startOver()
            viewModel.selectSection(SendMoneyViewModel.SECTION_HISTORY)
        }

        collectWhileStarted(viewModel.section) { section ->
            binding.sendMoneyTabs.selectSection(section)
            binding.sendMoneySendSection.isVisible = section == SendMoneyViewModel.SECTION_SEND
            binding.sendMoneyHistorySection.isVisible = section == SendMoneyViewModel.SECTION_HISTORY
        }
        collectWhileStarted(combine(viewModel.limits, viewModel.send, MoneyFormat.currency) { l, s, _ -> l to s }) { (limits, send) ->
            renderSend(limits, send)
        }
        collectWhileStarted(combine(viewModel.history, MoneyFormat.currency) { h, _ -> h }) { renderHistory(it) }
        collectWhileStarted(viewModel.events) { event ->
            if (event == SendMoneyViewModel.EVENT_SENT) {
                Nav.refreshNotificationBadge(activity)
            } else {
                Snackbar.make(binding.root, event, Snackbar.LENGTH_LONG).show()
            }
        }
        collectWhileStarted(viewModel.detail) { detail ->
            val fm = childFragmentManager
            if (detail != null && fm.findFragmentByTag(SendMoneyDetailSheet.TAG) == null && !fm.isStateSaved) {
                SendMoneyDetailSheet().show(fm, SendMoneyDetailSheet.TAG)
            }
        }
    }

    private fun startOver() {
        binding.sendMoneyRecipient.text = null
        binding.sendMoneyAmount.text = null
        binding.sendMoneyMemo.text = null
        viewModel.sendAnother()
    }

    private fun renderSend(limitsState: UiState<P2pLimits>, send: SendMoneyViewModel.SendState) {
        sendState.render(limitsState, EmptySpec(getString(R.string.title_send_money)), viewModel::loadLimits)
        val limits = limitsState.dataOrNull
        val accounts = limits?.fundingAccounts.orEmpty()
        if (limits != null) {
            binding.sendMoneyLimitPerPayment.text = MoneyFormat.format(limits.perPayment)
            binding.sendMoneyLimitDaily.text = MoneyFormat.format(limits.dailyLimit)
            binding.sendMoneyLimitRemaining.text = MoneyFormat.format(limits.remainingToday)
            binding.sendMoneyFromAccount.bindChoices(
                accounts.map { it.pickerLabel() },
                accounts.indexOfFirst { it.id == send.fromAccountId },
            ) { index -> viewModel.selectFromAccount(accounts[index].id) }
            binding.sendMoneyFromAccountLayout.helperText = if (accounts.isEmpty()) getString(R.string.pay_no_accounts) else null
        }

        binding.sendMoneyForm.isVisible = send.step == SendMoneyViewModel.Step.FORM
        binding.sendMoneyReview.isVisible = send.step == SendMoneyViewModel.Step.REVIEW
        binding.sendMoneySuccess.isVisible = send.step == SendMoneyViewModel.Step.SUCCESS
        binding.sendMoneyProgress.isVisible = send.busy
        binding.sendMoneyReviewButton.isEnabled = !send.busy && accounts.isNotEmpty()
        binding.sendMoneyConfirmButton.isEnabled = !send.busy
        binding.sendMoneyEditButton.isEnabled = !send.busy

        // Form
        binding.sendMoneyAmountLayout.prefixText = MoneyFormat.current.symbol
        binding.sendMoneyFromAccountLayout.showFieldError(send.fieldErrors[PayField.FROM_ACCOUNT])
        binding.sendMoneyRecipientLayout.showFieldError(send.fieldErrors[PayField.RECIPIENT])
        binding.sendMoneyAmountLayout.showFieldError(send.fieldErrors[PayField.AMOUNT])
        binding.sendMoneyMemoLayout.showFieldError(send.fieldErrors[PayField.MEMO])
        binding.sendMoneyFormError.textOrGone(send.formError)

        // Review
        val request = send.request
        val preview = send.preview
        if (send.step == SendMoneyViewModel.Step.REVIEW && request != null) {
            binding.sendMoneyReviewRecipient.text = preview?.recipientName
                ?.let { getString(R.string.send_money_recipient_with_email, it, request.recipient) }
                ?: request.recipient
            binding.sendMoneyReviewFrom.text =
                (preview?.fromAccount ?: accounts.firstOrNull { it.id == request.fromAccountId })?.pickerLabel()
            binding.sendMoneyReviewAmount.text = MoneyFormat.format(preview?.amount ?: request.amount)
            val memo = preview?.memo ?: request.memo
            binding.sendMoneyReviewMemo.textOrGone(memo)
            binding.sendMoneyReviewMemoLabel.isVisible = !memo.isNullOrBlank()
            binding.sendMoneyReviewRemaining.text = MoneyFormat.format(preview?.remainingTodayAfter)
            binding.sendMoneyReviewError.textOrGone(send.sendError)
            binding.sendMoneyConfirmButton.text =
                getString(if (send.sendError != null) R.string.send_money_retry else R.string.send_money_send_now)
        }

        // Success
        val payment = send.payment
        if (send.step == SendMoneyViewModel.Step.SUCCESS && payment != null) {
            binding.sendMoneySuccessTitle.text = getString(
                R.string.send_money_success_title,
                payment.counterpartyName ?: preview?.recipientName ?: request?.recipient.orEmpty(),
            )
            binding.sendMoneySuccessAmount.text = MoneyFormat.format(payment.amount ?: request?.amount)
            binding.sendMoneySuccessReference.textOrGone(payment.reference?.let { getString(R.string.send_money_success_reference, it) })
            Tone.SUCCESS.applyBubble(binding.sendMoneySuccessIcon)
        }
    }

    private fun renderHistory(state: UiState<List<P2pPayment>>) {
        binding.sendMoneyHistoryRefresh.isRefreshing = state is UiState.Content && state.refreshing
        historyState.render(
            state,
            empty = EmptySpec(
                title = getString(R.string.send_money_history_empty_title),
                text = getString(R.string.send_money_history_empty_text),
                icon = R.drawable.ic_send,
                tone = Tone.PRIMARY,
                actionText = getString(R.string.send_money_tab_send),
                onAction = { viewModel.selectSection(SendMoneyViewModel.SECTION_SEND) },
            ),
            onRetry = viewModel::loadHistory,
        ) { list -> adapter.submitList(list) { adapter.notifyItemRangeChanged(0, adapter.itemCount) } }
        if (state is UiState.Empty) adapter.submitList(emptyList())
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
