package xyz.digitalbank.demo.ui.notifications

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.annotation.DrawableRes
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import xyz.digitalbank.demo.R
import xyz.digitalbank.demo.data.model.Notification
import xyz.digitalbank.demo.databinding.ItemNotificationBinding
import xyz.digitalbank.demo.ui.common.Dates
import xyz.digitalbank.demo.ui.common.Destination
import xyz.digitalbank.demo.ui.common.NotificationLinks
import xyz.digitalbank.demo.ui.common.Tone
import java.util.Locale

class NotificationsAdapter(
    private val onClick: (Notification) -> Unit,
    private val onMenu: (Notification, View) -> Unit,
) : ListAdapter<Notification, NotificationsAdapter.Holder>(Diff) {

    init {
        setHasStableIds(true)
    }

    override fun getItemId(position: Int): Long = getItem(position).id ?: RecyclerView.NO_ID

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder =
        Holder(ItemNotificationBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: Holder, position: Int) = holder.bind(getItem(position))

    inner class Holder(private val binding: ItemNotificationBinding) : RecyclerView.ViewHolder(binding.root) {
        fun bind(item: Notification) {
            val context = binding.root.context
            val unread = item.read != true
            binding.notificationType.text = item.typeLabel ?: item.type
            binding.notificationContent.text = item.content
            binding.notificationTime.text = Dates.relative(item.timestamp)
            binding.notificationUnreadDot.isVisible = unread
            binding.notificationIcon.setImageResource(iconFor(item))
            Tone.of(item.tone).applyBubble(binding.notificationIcon)
            binding.root.setBackgroundColor(
                if (unread) ContextCompat.getColor(context, R.color.db_unread_highlight) else 0,
            )
            binding.root.foreground = ContextCompat.getDrawable(context, R.drawable.ripple_row)
            binding.root.contentDescription = listOfNotNull(
                if (unread) context.getString(R.string.notifications_unread) else null,
                binding.notificationType.text,
                item.content,
                binding.notificationTime.text,
            ).joinToString(". ")
            binding.root.setOnClickListener { onClick(item) }
            binding.notificationItemMenu.setOnClickListener { onMenu(item, it) }
        }
    }

    private object Diff : DiffUtil.ItemCallback<Notification>() {
        override fun areItemsTheSame(oldItem: Notification, newItem: Notification) = oldItem.id == newItem.id
        override fun areContentsTheSame(oldItem: Notification, newItem: Notification) = oldItem == newItem
    }

    companion object {
        @DrawableRes
        fun iconFor(item: Notification): Int {
            when (NotificationLinks.destinationFor(item.link)) {
                Destination.BILL_PAY -> return R.drawable.ic_receipt
                Destination.SEND_MONEY, Destination.SEND_MONEY_HISTORY -> return R.drawable.ic_send
                Destination.GOALS -> return R.drawable.ic_flag
                Destination.BUDGETS -> return R.drawable.ic_pie_chart
                Destination.RECURRING -> return R.drawable.ic_autorenew
                Destination.STATEMENTS -> return R.drawable.ic_description
                Destination.DISPUTES -> return R.drawable.ic_report_problem
                Destination.LOANS -> return R.drawable.ic_account_balance
                Destination.CARDS -> return R.drawable.baseline_credit_card_24
                Destination.ACCOUNTS -> return R.drawable.ic_wallet
                else -> Unit
            }
            val type = item.type?.uppercase(Locale.ROOT).orEmpty()
            return when {
                "DEPOSIT" in type -> R.drawable.ic_arrow_downward
                "WITHDRAW" in type -> R.drawable.ic_arrow_upward
                "TRANSFER" in type -> R.drawable.ic_swap_horiz
                "SECURITY" in type || "LOGIN" in type || "PASSWORD" in type -> R.drawable.ic_lock_outline
                else -> R.drawable.ic_notifications
            }
        }
    }
}
