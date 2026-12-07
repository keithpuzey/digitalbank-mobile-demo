package xyz.digitalbank.demo.ui.pay

import android.content.Context
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import xyz.digitalbank.demo.R
import xyz.digitalbank.demo.data.model.P2pPayment
import xyz.digitalbank.demo.databinding.SendMoneyHistoryItemBinding
import xyz.digitalbank.demo.ui.common.Dates
import xyz.digitalbank.demo.ui.common.MoneyFormat
import xyz.digitalbank.demo.ui.common.Tone
import xyz.digitalbank.demo.ui.common.showPill

class SendMoneyHistoryAdapter(private val onClick: (P2pPayment) -> Unit) :
    ListAdapter<P2pPayment, SendMoneyHistoryAdapter.Holder>(Diff) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder =
        Holder(SendMoneyHistoryItemBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: Holder, position: Int) = holder.bind(getItem(position))

    inner class Holder(private val binding: SendMoneyHistoryItemBinding) : RecyclerView.ViewHolder(binding.root) {
        init {
            binding.root.setOnClickListener {
                val position = bindingAdapterPosition
                if (position != RecyclerView.NO_POSITION) onClick(getItem(position))
            }
        }

        fun bind(item: P2pPayment) = bindP2p(binding, item)
    }

    private object Diff : DiffUtil.ItemCallback<P2pPayment>() {
        override fun areItemsTheSame(oldItem: P2pPayment, newItem: P2pPayment) = oldItem.reference == newItem.reference
        override fun areContentsTheSame(oldItem: P2pPayment, newItem: P2pPayment) = oldItem == newItem
    }

    companion object {
        fun directionLabel(context: Context, direction: String?): String =
            context.getString(if (P2pRules.isReceived(direction)) R.string.send_money_direction_received else R.string.send_money_direction_sent)

        fun directionTone(direction: String?): Tone = Tone.of(if (P2pRules.isReceived(direction)) P2pRules.RECEIVED else P2pRules.SENT)

        fun amountColor(direction: String?): Int = if (P2pRules.isReceived(direction)) R.color.amount_positive else R.color.amount_negative

        private fun bindP2p(binding: SendMoneyHistoryItemBinding, item: P2pPayment) {
            val context = binding.root.context
            val received = P2pRules.isReceived(item.direction)
            val tone = directionTone(item.direction)
            binding.sendMoneyHistoryItemIcon.setImageResource(if (received) R.drawable.ic_arrow_downward else R.drawable.ic_arrow_upward)
            tone.applyBubble(binding.sendMoneyHistoryItemIcon)
            binding.sendMoneyHistoryItemCounterparty.text = item.counterpartyName ?: context.getString(R.string.send_money_unknown_counterparty)
            binding.sendMoneyHistoryItemMemo.textOrGone(item.memo)
            binding.sendMoneyHistoryItemDate.text = Dates.formatShortDate(item.createdDate)
            binding.sendMoneyHistoryItemAmount.text = MoneyFormat.formatSigned(P2pRules.signedAmount(item.direction, item.amount))
            binding.sendMoneyHistoryItemAmount.setTextColor(ContextCompat.getColor(context, amountColor(item.direction)))
            val label = directionLabel(context, item.direction)
            binding.sendMoneyHistoryItemDirection.showPill(label, if (received) P2pRules.RECEIVED else P2pRules.SENT)
            binding.root.contentDescription = listOfNotNull(
                label,
                binding.sendMoneyHistoryItemCounterparty.text,
                binding.sendMoneyHistoryItemAmount.text,
                item.memo,
                binding.sendMoneyHistoryItemDate.text,
            ).joinToString(". ")
        }
    }
}
