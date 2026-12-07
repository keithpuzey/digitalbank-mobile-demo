package xyz.digitalbank.demo.ui.plan

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import xyz.digitalbank.demo.R
import xyz.digitalbank.demo.data.model.RecurringCharge
import xyz.digitalbank.demo.databinding.RecurringItemBinding
import xyz.digitalbank.demo.ui.common.Dates
import xyz.digitalbank.demo.ui.common.MoneyFormat
import xyz.digitalbank.demo.ui.common.showPill
import java.util.Locale

class RecurringAdapter(
    private val onDispute: (RecurringCharge) -> Unit,
) : ListAdapter<RecurringCharge, RecurringAdapter.Holder>(Diff) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder =
        Holder(RecurringItemBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: Holder, position: Int) = holder.bind(getItem(position))

    inner class Holder(private val binding: RecurringItemBinding) : RecyclerView.ViewHolder(binding.root) {
        fun bind(charge: RecurringCharge) {
            val context = binding.root.context
            val res = context.resources
            val status = PlanRules.recurringStatus(charge)
            val tone = PlanRules.recurringTone(status)
            val active = status != RecurringStatus.STOPPED
            val occurrences = charge.occurrences ?: 0

            binding.recurringItemIcon.setImageResource(R.drawable.ic_autorenew)
            tone.applyBubble(binding.recurringItemIcon)
            binding.recurringItemName.text = charge.name
            binding.recurringItemDetails.text = listOfNotNull(
                charge.categoryName?.takeIf { it.isNotBlank() },
                charge.accountName?.takeIf { it.isNotBlank() },
                res.getQuantityString(R.plurals.recurring_charges_count, occurrences, occurrences),
            ).joinToString(" · ")
            val statusLabel = context.getString(
                when (status) {
                    RecurringStatus.PRICE_INCREASED -> R.string.recurring_status_increased
                    RecurringStatus.ACTIVE -> R.string.recurring_status_active
                    RecurringStatus.STOPPED -> R.string.recurring_status_stopped
                },
            )
            binding.recurringItemStatus.showPill(statusLabel, tone.name)
            binding.recurringItemFrequency.text = charge.frequencyLabel
                ?: charge.frequency?.lowercase(Locale.ROOT)?.replaceFirstChar { it.titlecase(Locale.ROOT) }
            binding.recurringItemAmount.text = MoneyFormat.format(charge.lastAmount)
            binding.recurringItemAnnual.text = context.getString(R.string.recurring_annual, MoneyFormat.format(charge.annualCost))

            val change = charge.priceChange?.abs()
            when (PlanRules.priceTrend(charge)) {
                PriceTrend.UP -> {
                    binding.recurringItemChange.isVisible = change != null && change.signum() > 0
                    binding.recurringItemChange.text = context.getString(R.string.recurring_price_up, MoneyFormat.format(change))
                    binding.recurringItemChange.setTextColor(ContextCompat.getColor(context, R.color.amount_negative))
                }
                PriceTrend.DOWN -> {
                    binding.recurringItemChange.isVisible = true
                    binding.recurringItemChange.text = context.getString(R.string.recurring_price_down, MoneyFormat.format(change))
                    binding.recurringItemChange.setTextColor(ContextCompat.getColor(context, R.color.amount_positive))
                }
                PriceTrend.NONE -> binding.recurringItemChange.isVisible = false
            }

            binding.recurringItemLast.isVisible = !charge.lastDate.isNullOrBlank()
            binding.recurringItemLast.text = context.getString(R.string.recurring_last_charged, Dates.formatShortDate(charge.lastDate))
            binding.recurringItemNext.isVisible = active && !charge.nextExpectedDate.isNullOrBlank()
            binding.recurringItemNext.text = context.getString(R.string.recurring_next_expected, Dates.formatShortDate(charge.nextExpectedDate))

            // Stopped charges are muted; only active ones with a known last transaction can be disputed.
            binding.recurringItemBody.alpha = if (active) 1f else 0.6f
            binding.recurringItemDispute.isVisible = active && charge.lastTransactionId != null
            binding.recurringItemDispute.contentDescription = "${context.getString(R.string.recurring_dispute)} ${charge.name.orEmpty()}"
            binding.recurringItemDispute.setOnClickListener { onDispute(charge) }
            binding.root.contentDescription = context.getString(
                R.string.recurring_item_description, charge.name.orEmpty(), binding.recurringItemAmount.text,
                binding.recurringItemFrequency.text, statusLabel,
            )
        }
    }

    private object Diff : DiffUtil.ItemCallback<RecurringCharge>() {
        override fun areItemsTheSame(oldItem: RecurringCharge, newItem: RecurringCharge) =
            oldItem.name == newItem.name && oldItem.accountName == newItem.accountName
        override fun areContentsTheSame(oldItem: RecurringCharge, newItem: RecurringCharge) = oldItem == newItem
    }
}
