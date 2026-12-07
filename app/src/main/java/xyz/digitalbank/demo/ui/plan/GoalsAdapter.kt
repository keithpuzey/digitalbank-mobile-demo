package xyz.digitalbank.demo.ui.plan

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.view.isVisible
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import xyz.digitalbank.demo.R
import xyz.digitalbank.demo.data.model.Goal
import xyz.digitalbank.demo.databinding.GoalsItemBinding
import xyz.digitalbank.demo.ui.common.Dates
import xyz.digitalbank.demo.ui.common.MoneyFormat
import xyz.digitalbank.demo.ui.common.showPill
import java.math.BigDecimal
import kotlin.math.abs

class GoalsAdapter(
    private val onAddMoney: (Goal) -> Unit,
    private val onWithdraw: (Goal) -> Unit,
    private val onDelete: (Goal) -> Unit,
) : ListAdapter<Goal, GoalsAdapter.Holder>(Diff) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder =
        Holder(GoalsItemBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: Holder, position: Int) = holder.bind(getItem(position))

    inner class Holder(private val binding: GoalsItemBinding) : RecyclerView.ViewHolder(binding.root) {
        fun bind(goal: Goal) {
            val context = binding.root.context
            val res = context.resources
            val status = PlanRules.goalStatus(goal)
            val tone = PlanRules.goalTone(status)
            val percent = goal.percent ?: PlanRules.percentOf(goal.savedAmount, goal.targetAmount)
            val progress = PlanRules.progress(percent)
            val saved = MoneyFormat.format(goal.savedAmount ?: BigDecimal.ZERO)
            val target = MoneyFormat.format(goal.targetAmount ?: BigDecimal.ZERO)

            binding.goalsItemIcon.setImageResource(GoalIcon.of(goal.icon).drawable)
            tone.applyBubble(binding.goalsItemIcon)
            binding.goalsItemName.text = goal.name
            binding.goalsItemCategory.text = goal.iconLabel
            binding.goalsItemCategory.isVisible = !goal.iconLabel.isNullOrBlank()
            binding.goalsItemStatus.showPill(
                context.getString(
                    when (status) {
                        GoalStatus.COMPLETED -> R.string.goals_status_completed
                        GoalStatus.OVERDUE -> R.string.goals_status_overdue
                        GoalStatus.ACTIVE -> R.string.goals_status_active
                    },
                ),
                tone.name,
            )
            binding.goalsItemSaved.text = context.getString(R.string.goals_saved_of, saved, target)
            binding.goalsItemPercent.text = context.getString(R.string.goals_percent, progress)
            binding.goalsItemProgress.showProgress(progress, tone)

            binding.goalsItemRemaining.text = if (status == GoalStatus.COMPLETED) {
                context.getString(R.string.goals_reached)
            } else {
                context.getString(R.string.goals_remaining, MoneyFormat.format(goal.remaining ?: BigDecimal.ZERO))
            }

            binding.goalsItemDate.text = if (goal.targetDate.isNullOrBlank()) {
                context.getString(R.string.goals_no_target_date)
            } else {
                val target = context.getString(R.string.goals_target_date, Dates.formatDate(goal.targetDate))
                val days = goal.daysRemaining
                when {
                    status == GoalStatus.COMPLETED || days == null -> target
                    goal.overdue == true || days < 0 -> "$target · " + context.getString(
                        R.string.goals_overdue_by, res.getQuantityString(R.plurals.goals_days, abs(days), abs(days)),
                    )
                    else -> "$target · " + res.getQuantityString(R.plurals.goals_days_left, days, days)
                }
            }

            val monthly = goal.monthlyNeeded
            binding.goalsItemMonthly.isVisible = status != GoalStatus.COMPLETED && monthly != null && monthly.signum() > 0
            if (monthly != null) binding.goalsItemMonthly.text = context.getString(R.string.goals_monthly_needed, MoneyFormat.format(monthly))

            binding.goalsItemAccount.isVisible = !goal.accountName.isNullOrBlank()
            binding.goalsItemAccount.text = context.getString(R.string.goals_linked_account, goal.accountName.orEmpty())

            binding.goalsItemWithdraw.isEnabled = (goal.savedAmount?.signum() ?: 0) > 0
            binding.goalsItemAddMoney.setOnClickListener { onAddMoney(goal) }
            binding.goalsItemWithdraw.setOnClickListener { onWithdraw(goal) }
            binding.goalsItemDelete.setOnClickListener { onDelete(goal) }
            binding.goalsItemAddMoney.contentDescription = "${context.getString(R.string.goals_add_money)} ${goal.name.orEmpty()}"
            binding.goalsItemWithdraw.contentDescription = "${context.getString(R.string.goals_withdraw)} ${goal.name.orEmpty()}"
            binding.goalsItemDelete.contentDescription = "${context.getString(R.string.goals_delete)} ${goal.name.orEmpty()}"
            binding.root.contentDescription = context.getString(R.string.goals_item_description, goal.name.orEmpty(), saved, target, progress)
        }
    }

    private object Diff : DiffUtil.ItemCallback<Goal>() {
        override fun areItemsTheSame(oldItem: Goal, newItem: Goal) = oldItem.id == newItem.id
        override fun areContentsTheSame(oldItem: Goal, newItem: Goal) = oldItem == newItem
    }
}
