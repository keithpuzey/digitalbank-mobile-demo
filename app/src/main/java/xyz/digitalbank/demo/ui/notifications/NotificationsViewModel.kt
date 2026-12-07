package xyz.digitalbank.demo.ui.notifications

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import xyz.digitalbank.demo.data.BankRepository
import xyz.digitalbank.demo.data.model.Notification
import xyz.digitalbank.demo.ui.common.ApiResult
import xyz.digitalbank.demo.ui.common.UiState

class NotificationsViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = BankRepository(application)
    private val _state = MutableStateFlow<UiState<List<Notification>>>(UiState.Loading)
    val state: StateFlow<UiState<List<Notification>>> = _state.asStateFlow()

    private val _unreadCount = MutableStateFlow(0)
    val unreadCount: StateFlow<Int> = _unreadCount.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 2)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    private var loadJob: Job? = null

    init {
        load()
    }

    private val items: List<Notification> get() = _state.value.dataOrNull.orEmpty()

    fun load() {
        loadJob?.cancel()
        val previous = _state.value.dataOrNull
        _state.value = if (previous != null) UiState.Content(previous, refreshing = true) else UiState.Loading
        loadJob = viewModelScope.launch {
            when (val result = repository.notifications()) {
                is ApiResult.Success -> publish(result.data)
                is ApiResult.Error -> if (previous != null) {
                    publish(previous)
                    report(result)
                } else {
                    _state.value = UiState.Error(result.message)
                }
            }
        }
    }

    /**
     * Marks [notification] read/unread. Optimistic; reverted on failure. Pass [scope] = the activity's
     * lifecycleScope when the screen is about to be left (e.g. tap → navigate) so the request isn't cancelled.
     */
    fun setRead(notification: Notification, read: Boolean, scope: CoroutineScope = viewModelScope) {
        val id = notification.id ?: return
        if (notification.read == read) return
        val before = items
        publish(before.map { if (it.id == id) it.copy(read = read) else it })
        scope.launch {
            repository.markNotificationRead(id, read).onError {
                publish(before)
                report(it)
            }
        }
    }

    fun markAllRead() {
        val before = items
        if (before.none { it.read != true }) return
        publish(before.map { it.copy(read = true) })
        viewModelScope.launch {
            repository.markAllNotificationsRead().onError {
                publish(before)
                report(it)
            }
        }
    }

    fun delete(notification: Notification) {
        val id = notification.id ?: return
        val before = items
        publish(before.filterNot { it.id == id })
        viewModelScope.launch {
            repository.deleteNotification(id)
                .onSuccess { _messages.tryEmit(DELETED) }
                .onError {
                    publish(before)
                    report(it)
                }
        }
    }

    private fun publish(list: List<Notification>) {
        _state.value = if (list.isEmpty()) UiState.Empty else UiState.Content(list)
        _unreadCount.value = list.count { it.read != true }
    }

    private fun report(error: ApiResult.Error) {
        if (!error.isSessionExpired) _messages.tryEmit(error.message)
    }

    companion object {
        /** Message token for "deleted" (the fragment shows a localized text). */
        const val DELETED = "\u0000deleted"
    }
}
