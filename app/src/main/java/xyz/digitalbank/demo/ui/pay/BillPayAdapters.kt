package xyz.digitalbank.demo.ui.pay

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import xyz.digitalbank.demo.R
import xyz.digitalbank.demo.data.model.BillPaymentHistory
import xyz.digitalbank.demo.data.model.BudgetCategory
import xyz.digitalbank.demo.data.model.Payee
import xyz.digitalbank.demo.data.model.ScheduledPayment
import xyz.digitalbank.demo.databinding.BillPayHistoryItemBinding
import xyz.digitalbank.demo.databinding.BillPayPayeeItemBinding
import xyz.digitalbank.demo.databinding.BillPayScheduledItemBinding
import xyz.digitalbank.demo.ui.common.Dates
import xyz.digitalbank.demo.ui.common.MoneyFormat
import xyz.digitalbank.demo.ui.common.Tone
import xyz.digitalbank.demo.ui.common.showPill

private class IdDiff<T : Any>(private val id: (T) -> Any?) : DiffUtil.ItemCallback<T>() {
    override fun areItemsTheSame(oldItem: T, newItem: T) = id(oldItem) == id(newItem)

    @Suppress("DiffUtilEquals")
    override fun areContentsTheSame(oldItem: T, newItem: T) = oldItem == newItem
}

/** Scheduled bill payments with a Cancel action for ACTIVE ones. */
class BillPayScheduledAdapter(private val onCancel: (ScheduledPayment) -> Unit) :
    ListAdapter<ScheduledPayment, BillPayScheduledAdapter.Holder>(IdDiff<ScheduledPayment> { it.id }) {

    /** Ids with a running cancel request (button disabled). */
    var pending: Set<Long> = emptySet()
        set(value) {
            if (field == value) return
            field = value
            notifyItemRangeChanged(0, itemCount)
        }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        Holder(BillPayScheduledItemBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: Holder, position: Int) = holder.bind(getItem(position))

    inner class Holder(private val binding: BillPayScheduledItemBinding) : RecyclerView.ViewHolder(binding.root) {
        fun bind(item: ScheduledPayment) {
            val context = binding.root.context
            val tone = Tone.of(item.status)
            binding.billPayScheduledItemIcon.setImageResource(
                if (item.frequency == BillPayRules.ONCE) R.drawable.ic_receipt else R.drawable.ic_autorenew,
            )
            tone.applyBubble(binding.billPayScheduledItemIcon)
            binding.billPayScheduledItemPayee.text = item.payeeName
            binding.billPayScheduledItemAmount.text = MoneyFormat.format(item.amount)
            binding.billPayScheduledItemDetails.textOrGone(
                listOfNotNull(item.frequencyLabel ?: item.frequency, item.fromAccountName).joinToString(" · "),
            )
            val active = BillPayRules.canCancel(item.status)
            binding.billPayScheduledItemNext.textOrGone(
                item.nextPaymentDate?.takeIf { active }?.let { context.getString(R.string.bill_pay_next_payment, Dates.formatDate(it)) },
            )
            binding.billPayScheduledItemLastResult.textOrGone(
                item.lastResult?.let { result ->
                    item.lastPaymentDate?.let { context.getString(R.string.bill_pay_last_result_on, result, Dates.formatDate(it)) } ?: result
                },
            )
            binding.billPayScheduledItemStatus.showPill(BillPayLabels.status(context, item.status), item.status)
            binding.billPayScheduledItemCancel.isVisible = active
            binding.billPayScheduledItemCancel.isEnabled = item.id !in pending
            binding.billPayScheduledItemCancel.contentDescription =
                context.getString(R.string.bill_pay_cancel_payment_to, item.payeeName.orEmpty())
            binding.billPayScheduledItemCancel.setOnClickListener { onCancel(item) }
        }
    }
}

/** Bill payment history (PAID / FAILED). */
class BillPayHistoryAdapter : ListAdapter<BillPaymentHistory, BillPayHistoryAdapter.Holder>(IdDiff<BillPaymentHistory> { it.id }) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        Holder(BillPayHistoryItemBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: Holder, position: Int) = holder.bind(getItem(position))

    class Holder(private val binding: BillPayHistoryItemBinding) : RecyclerView.ViewHolder(binding.root) {
        fun bind(item: BillPaymentHistory) {
            val context = binding.root.context
            val tone = Tone.of(item.status)
            binding.billPayHistoryItemIcon.setImageResource(if (tone == Tone.DANGER) R.drawable.ic_error_outline else R.drawable.ic_receipt)
            tone.applyBubble(binding.billPayHistoryItemIcon)
            binding.billPayHistoryItemPayee.text = item.payeeName
            val paid = item.status.equals("PAID", ignoreCase = true)
            binding.billPayHistoryItemAmount.text = MoneyFormat.format(item.amount?.let { if (paid) it.abs().negate() else it.abs() })
            binding.billPayHistoryItemAmount.setTextColor(
                ContextCompat.getColor(context, if (paid) R.color.amount_negative else R.color.db_on_surface_variant),
            )
            binding.billPayHistoryItemDate.text = Dates.formatDate(item.paymentDate)
            binding.billPayHistoryItemStatus.showPill(BillPayLabels.status(context, item.status), item.status)
            binding.billPayHistoryItemMessage.textOrGone(item.message)
            binding.billPayHistoryItemTxn.textOrGone(
                item.transactionNumber?.let { context.getString(R.string.bill_pay_transaction_number, it) },
            )
        }
    }
}

/** Payees with a delete button. */
class BillPayPayeesAdapter(private val onDelete: (Payee) -> Unit) :
    ListAdapter<Payee, BillPayPayeesAdapter.Holder>(IdDiff<Payee> { it.id }) {

    var categories: List<BudgetCategory> = emptyList()
        set(value) {
            if (field == value) return
            field = value
            notifyItemRangeChanged(0, itemCount)
        }

    var pending: Set<Long> = emptySet()
        set(value) {
            if (field == value) return
            field = value
            notifyItemRangeChanged(0, itemCount)
        }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        Holder(BillPayPayeeItemBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: Holder, position: Int) = holder.bind(getItem(position))

    inner class Holder(private val binding: BillPayPayeeItemBinding) : RecyclerView.ViewHolder(binding.root) {
        fun bind(item: Payee) {
            val context = binding.root.context
            Tone.INFO.applyBubble(binding.billPayPayeeItemIcon)
            binding.billPayPayeeItemName.text = item.name
            val category = categories.firstOrNull { it.code == item.categoryCode }?.name ?: item.categoryCode
            val reference = (item.maskedReference ?: item.accountReference)?.let { context.getString(R.string.bill_pay_payee_account, it) }
            binding.billPayPayeeItemReference.textOrGone(listOfNotNull(reference, category).joinToString(" · "))
            binding.billPayPayeeItemDelete.isEnabled = item.id !in pending
            binding.billPayPayeeItemDelete.contentDescription = context.getString(R.string.bill_pay_delete_payee_named, item.name.orEmpty())
            binding.billPayPayeeItemDelete.setOnClickListener { onDelete(item) }
        }
    }
}

internal object BillPayLabels {
    fun status(context: android.content.Context, status: String?): String? = when (status?.uppercase()) {
        null -> null
        "ACTIVE" -> context.getString(R.string.bill_pay_status_active)
        "COMPLETED" -> context.getString(R.string.bill_pay_status_completed)
        "FAILED" -> context.getString(R.string.bill_pay_status_failed)
        "CANCELLED" -> context.getString(R.string.bill_pay_status_cancelled)
        "PAID" -> context.getString(R.string.bill_pay_status_paid)
        else -> status
    }

    fun frequency(context: android.content.Context, code: String): String = when (code) {
        "WEEKLY" -> context.getString(R.string.bill_pay_frequency_weekly)
        "BIWEEKLY" -> context.getString(R.string.bill_pay_frequency_biweekly)
        "MONTHLY" -> context.getString(R.string.bill_pay_frequency_monthly)
        else -> context.getString(R.string.bill_pay_frequency_once)
    }
}
