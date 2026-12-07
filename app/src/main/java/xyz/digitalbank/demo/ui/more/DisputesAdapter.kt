package xyz.digitalbank.demo.ui.more

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.view.isVisible
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import xyz.digitalbank.demo.R
import xyz.digitalbank.demo.data.model.Dispute
import xyz.digitalbank.demo.databinding.DisputesItemBinding
import xyz.digitalbank.demo.ui.common.Dates
import xyz.digitalbank.demo.ui.common.MoneyFormat

class DisputesAdapter(
    private val onWithdraw: (Dispute) -> Unit,
) : ListAdapter<Dispute, DisputesAdapter.Holder>(Diff) {

    /** Ids of disputes being withdrawn (their button is disabled). */
    var withdrawing: Set<Long> = emptySet()
        set(value) {
            if (field == value) return
            field = value
            notifyDataSetChanged()
        }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        Holder(DisputesItemBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: Holder, position: Int) = holder.bind(getItem(position))

    inner class Holder(private val binding: DisputesItemBinding) : RecyclerView.ViewHolder(binding.root) {
        fun bind(dispute: Dispute) {
            val context = binding.root.context
            val status = if (DisputeRules.isUnderReview(dispute.status)) {
                context.getString(R.string.disputes_status_under_review)
            } else {
                dispute.statusLabel ?: dispute.status.orEmpty()
            }
            binding.disputesItemStatus.text = status
            DisputeRules.tone(dispute.status).applyPill(binding.disputesItemStatus)
            binding.disputesItemAmount.text = MoneyFormat.format(dispute.amount?.abs())
            binding.disputesItemDescription.text = dispute.transactionDescription
            binding.disputesItemMeta.text = listOfNotNull(
                dispute.transactionNumber?.let { "#$it" },
                dispute.transactionDate?.let { Dates.formatDate(it) },
                dispute.accountName,
            ).joinToString(" · ")
            binding.disputesItemReason.text = context.getString(R.string.disputes_reason_label, dispute.reasonLabel ?: dispute.reason.orEmpty())
            binding.disputesItemDetails.text = dispute.details
            binding.disputesItemDetails.isVisible = !dispute.details.isNullOrBlank()
            binding.disputesItemResolution.text = dispute.resolutionNote?.let { context.getString(R.string.disputes_resolution, it) }
            binding.disputesItemResolution.isVisible = !dispute.resolutionNote.isNullOrBlank()
            binding.disputesItemRefund.text = dispute.refundTransactionNumber?.let { context.getString(R.string.disputes_refund, it) }
            binding.disputesItemRefund.isVisible = !dispute.refundTransactionNumber.isNullOrBlank()
            binding.disputesItemOpened.text = context.getString(R.string.disputes_opened, Dates.formatDate(dispute.createdDate))
            binding.disputesItemOpened.isVisible = !dispute.createdDate.isNullOrBlank()

            val canWithdraw = DisputeRules.canWithdraw(dispute.status)
            binding.disputesItemWithdraw.isVisible = canWithdraw
            binding.disputesItemWithdraw.isEnabled = dispute.id !in withdrawing
            binding.disputesItemWithdraw.contentDescription =
                "${context.getString(R.string.disputes_withdraw)}, ${dispute.transactionDescription.orEmpty()}"
            binding.disputesItemWithdraw.setOnClickListener { onWithdraw(dispute) }
            binding.root.contentDescription = context.getString(
                R.string.disputes_item_description,
                dispute.transactionDescription.orEmpty(),
                dispute.transactionNumber.orEmpty(),
                status,
            )
        }
    }

    private object Diff : DiffUtil.ItemCallback<Dispute>() {
        override fun areItemsTheSame(oldItem: Dispute, newItem: Dispute) = oldItem.id == newItem.id
        override fun areContentsTheSame(oldItem: Dispute, newItem: Dispute) = oldItem == newItem
    }
}
