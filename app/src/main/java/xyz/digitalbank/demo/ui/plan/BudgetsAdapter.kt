package xyz.digitalbank.demo.ui.plan

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import xyz.digitalbank.demo.R
import xyz.digitalbank.demo.data.model.Budget
import xyz.digitalbank.demo.databinding.BudgetsItemBinding
import xyz.digitalbank.demo.ui.common.MoneyFormat
import xyz.digitalbank.demo.ui.common.showPill
import java.math.BigDecimal
import java.util.Locale

class BudgetsAdapter(
    private val onEdit: (Budget) -> Unit,
    private val onDelete: (Budget) -> Unit,
) : ListAdapter<Budget, BudgetsAdapter.Holder>(Diff) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder =
        Holder(BudgetsItemBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: Holder, position: Int) = holder.bind(getItem(position))

    inner class Holder(private val binding: BudgetsItemBinding) : RecyclerView.ViewHolder(binding.root) {
        fun bind(budget: Budget) {
            val context = binding.root.context
            val name = budget.categoryName ?: budget.categoryCode.orEmpty()
            val tone = PlanRules.budgetTone(budget.status)
            val over = PlanRules.isOver(budget)
            val percent = budget.percent ?: PlanRules.percentOf(budget.spent, budget.limit)
            val spent = MoneyFormat.format(budget.spent ?: BigDecimal.ZERO)
            val limit = MoneyFormat.format(budget.limit ?: BigDecimal.ZERO)
            val statusLabel = context.getString(
                when (budget.status?.uppercase(Locale.ROOT)) {
                    "OVER" -> R.string.budgets_status_over
                    "WARNING" -> R.string.budgets_status_warning
                    else -> R.string.budgets_status_ok
                },
            )

            binding.budgetsItemName.text = name
            binding.budgetsItemStatus.showPill(statusLabel, tone.name)
            binding.budgetsItemProgress.showProgress(PlanRules.progress(percent), tone)
            binding.budgetsItemSpent.text = context.getString(R.string.budgets_spent_of, spent, limit)
            binding.budgetsItemRemaining.text = if (over) {
                context.getString(R.string.budgets_over_by, MoneyFormat.format(budget.overBy ?: BigDecimal.ZERO))
            } else {
                context.getString(R.string.budgets_left, MoneyFormat.format(budget.remaining ?: BigDecimal.ZERO))
            }
            binding.budgetsItemRemaining.setTextColor(
                ContextCompat.getColor(context, if (over) R.color.amount_negative else R.color.db_on_surface),
            )
            binding.budgetsItemEdit.contentDescription = context.getString(R.string.budgets_edit, name)
            binding.budgetsItemDelete.contentDescription = context.getString(R.string.budgets_delete, name)
            binding.budgetsItemEdit.setOnClickListener { onEdit(budget) }
            binding.budgetsItemDelete.setOnClickListener { onDelete(budget) }
            binding.root.contentDescription = context.getString(
                R.string.budgets_item_description, name, spent, limit, binding.budgetsItemRemaining.text,
            )
        }
    }

    private object Diff : DiffUtil.ItemCallback<Budget>() {
        override fun areItemsTheSame(oldItem: Budget, newItem: Budget) = oldItem.categoryCode == newItem.categoryCode
        override fun areContentsTheSame(oldItem: Budget, newItem: Budget) = oldItem == newItem
    }
}
