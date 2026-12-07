package xyz.digitalbank.demo.ui.pay

import android.content.DialogInterface
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.fragment.app.viewModels
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import kotlinx.coroutines.flow.combine
import xyz.digitalbank.demo.R
import xyz.digitalbank.demo.databinding.SendMoneyDetailSheetBinding
import xyz.digitalbank.demo.ui.common.Dates
import xyz.digitalbank.demo.ui.common.MoneyFormat
import xyz.digitalbank.demo.ui.common.collectWhileStarted
import xyz.digitalbank.demo.ui.common.showPill

/** Payment detail (GET api/v1/p2p/{reference}); state lives in the parent [SendMoneyViewModel]. */
class SendMoneyDetailSheet : BottomSheetDialogFragment() {

    private var _binding: SendMoneyDetailSheetBinding? = null
    private val binding get() = _binding!!
    private val viewModel: SendMoneyViewModel by viewModels(ownerProducer = { requireParentFragment() })

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = SendMoneyDetailSheetBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        collectWhileStarted(combine(viewModel.detail, MoneyFormat.currency) { detail, _ -> detail }) { detail ->
            if (detail == null) {
                dismissAllowingStateLoss()
                return@collectWhileStarted
            }
            val context = requireContext()
            val payment = detail.payment
            val direction = payment?.direction
            binding.sendMoneyDetailProgress.isVisible = detail.loading
            binding.sendMoneyDetailError.textOrGone(detail.error)
            binding.sendMoneyDetailIcon.setImageResource(
                if (P2pRules.isReceived(direction)) R.drawable.ic_arrow_downward else R.drawable.ic_arrow_upward,
            )
            SendMoneyHistoryAdapter.directionTone(direction).applyBubble(binding.sendMoneyDetailIcon)
            binding.sendMoneyDetailCounterparty.text = payment?.counterpartyName ?: getString(R.string.send_money_unknown_counterparty)
            binding.sendMoneyDetailDirection.showPill(
                SendMoneyHistoryAdapter.directionLabel(context, direction),
                if (P2pRules.isReceived(direction)) P2pRules.RECEIVED else P2pRules.SENT,
            )
            binding.sendMoneyDetailAmount.text = MoneyFormat.formatSigned(P2pRules.signedAmount(direction, payment?.amount))
            binding.sendMoneyDetailAmount.setTextColor(ContextCompat.getColor(context, SendMoneyHistoryAdapter.amountColor(direction)))
            binding.sendMoneyDetailReference.text = payment?.reference ?: detail.reference
            binding.sendMoneyDetailDate.text = Dates.formatDate(payment?.createdDate)
            binding.sendMoneyDetailMemo.textOrGone(payment?.memo)
            binding.sendMoneyDetailMemoLabel.isVisible = !payment?.memo.isNullOrBlank()
            binding.sendMoneyDetailStatus.showPill(payment?.status)
            binding.sendMoneyDetailStatusLabel.isVisible = !payment?.status.isNullOrBlank()
        }
    }

    override fun onDismiss(dialog: DialogInterface) {
        super.onDismiss(dialog)
        if (activity?.isChangingConfigurations != true) viewModel.closeDetail()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    companion object {
        const val TAG = "send_money_detail"
    }
}
