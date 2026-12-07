package xyz.digitalbank.demo.ui.notifications

import android.graphics.Canvas
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.PopupMenu
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.divider.MaterialDividerItemDecoration
import com.google.android.material.snackbar.Snackbar
import xyz.digitalbank.demo.R
import xyz.digitalbank.demo.data.model.Notification
import xyz.digitalbank.demo.databinding.FragmentNotificationsBinding
import xyz.digitalbank.demo.ui.common.EmptySpec
import xyz.digitalbank.demo.ui.common.Nav
import xyz.digitalbank.demo.ui.common.NotificationLinks
import xyz.digitalbank.demo.ui.common.ShellHost
import xyz.digitalbank.demo.ui.common.StateView
import xyz.digitalbank.demo.ui.common.TitledScreen
import xyz.digitalbank.demo.ui.common.Tone
import xyz.digitalbank.demo.ui.common.UiState
import xyz.digitalbank.demo.ui.common.collectWhileStarted

/**
 * Notifications (GET api/v1/notifications): tap = mark read + open the matching screen, menu = read/unread/delete,
 * swipe = delete, "Mark all read". Keeps the toolbar badge in sync.
 */
class NotificationsFragment : Fragment(), TitledScreen {

    private var _binding: FragmentNotificationsBinding? = null
    private val binding get() = _binding!!
    private val viewModel: NotificationsViewModel by viewModels()
    private lateinit var stateView: StateView
    private lateinit var adapter: NotificationsAdapter

    override val screenTitle: CharSequence get() = getString(R.string.title_notifications)

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentNotificationsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        stateView = StateView(binding.notificationsState, binding.notificationsList)
        adapter = NotificationsAdapter(onClick = ::open, onMenu = ::showItemMenu)
        binding.notificationsList.layoutManager = LinearLayoutManager(requireContext())
        binding.notificationsList.adapter = adapter
        binding.notificationsList.addItemDecoration(
            MaterialDividerItemDecoration(requireContext(), LinearLayoutManager.VERTICAL).apply {
                dividerColor = ContextCompat.getColor(requireContext(), R.color.db_outline)
                isLastItemDecorated = false
            },
        )
        ItemTouchHelper(SwipeToDelete()).attachToRecyclerView(binding.notificationsList)

        binding.notificationsRefresh.setOnRefreshListener { viewModel.load() }
        binding.notificationsMarkAllRead.setOnClickListener { viewModel.markAllRead() }

        collectWhileStarted(viewModel.state) { render(it) }
        collectWhileStarted(viewModel.unreadCount) { count ->
            binding.notificationsUnreadSummary.text = if (count > 0) {
                resources.getQuantityString(R.plurals.notifications_unread_count, count, count)
            } else {
                getString(R.string.notifications_all_caught_up)
            }
            binding.notificationsMarkAllRead.isEnabled = count > 0
            if (viewModel.state.value !is UiState.Loading && viewModel.state.value !is UiState.Error) {
                (activity as? ShellHost)?.setNotificationBadge(count)
            }
        }
        collectWhileStarted(viewModel.messages) { message ->
            val text = if (message == NotificationsViewModel.DELETED) getString(R.string.notifications_deleted) else message
            Snackbar.make(binding.root, text, Snackbar.LENGTH_SHORT).show()
        }
    }

    private fun render(state: UiState<List<Notification>>) {
        binding.notificationsRefresh.isRefreshing = state is UiState.Content && state.refreshing
        stateView.render(
            state,
            empty = EmptySpec(
                title = getString(R.string.notifications_empty_title),
                text = getString(R.string.notifications_empty_text),
                icon = R.drawable.ic_notifications,
                tone = Tone.PRIMARY,
                actionText = getString(R.string.action_refresh),
                onAction = viewModel::load,
            ),
            onRetry = viewModel::load,
        ) { adapter.submitList(it) }
        if (state is UiState.Empty) adapter.submitList(emptyList())
    }

    private fun open(notification: Notification) {
        val activity = requireActivity()
        val destination = NotificationLinks.destinationFor(notification.link)
        // Navigating away may destroy this screen's ViewModel: run the request in the activity's scope.
        viewModel.setRead(notification, read = true, scope = activity.lifecycleScope)
        (activity as? ShellHost)?.setNotificationBadge(viewModel.unreadCount.value)
        if (destination != null) Nav.go(activity, destination)
    }

    private fun showItemMenu(notification: Notification, anchor: View) {
        val popup = PopupMenu(requireContext(), anchor)
        popup.inflate(R.menu.menu_notification_item)
        popup.menu.findItem(R.id.notification_action_toggle_read).setTitle(
            if (notification.read == true) R.string.notifications_mark_unread else R.string.notifications_mark_read,
        )
        popup.setOnMenuItemClickListener { item ->
            when (item.itemId) {
                R.id.notification_action_toggle_read -> viewModel.setRead(notification, read = notification.read != true)
                R.id.notification_action_delete -> viewModel.delete(notification)
            }
            true
        }
        popup.show()
    }

    private inner class SwipeToDelete : ItemTouchHelper.SimpleCallback(0, ItemTouchHelper.LEFT or ItemTouchHelper.RIGHT) {
        private val background = ContextCompat.getDrawable(requireContext(), R.drawable.bg_swipe_delete)

        override fun onMove(rv: RecyclerView, vh: RecyclerView.ViewHolder, target: RecyclerView.ViewHolder) = false

        override fun onSwiped(viewHolder: RecyclerView.ViewHolder, direction: Int) {
            val position = viewHolder.bindingAdapterPosition
            if (position != RecyclerView.NO_POSITION) viewModel.delete(adapter.currentList[position])
        }

        override fun onChildDraw(
            c: Canvas, recyclerView: RecyclerView, viewHolder: RecyclerView.ViewHolder,
            dX: Float, dY: Float, actionState: Int, isCurrentlyActive: Boolean,
        ) {
            val item = viewHolder.itemView
            background?.let {
                if (dX > 0) it.setBounds(item.left, item.top, item.left + dX.toInt(), item.bottom)
                else it.setBounds(item.right + dX.toInt(), item.top, item.right, item.bottom)
                it.draw(c)
            }
            super.onChildDraw(c, recyclerView, viewHolder, dX, dY, actionState, isCurrentlyActive)
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
