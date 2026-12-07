package xyz.digitalbank.demo.ui.common

import android.view.View
import androidx.annotation.DrawableRes
import androidx.core.view.isVisible
import xyz.digitalbank.demo.R
import xyz.digitalbank.demo.databinding.ComponentEmptyStateBinding
import xyz.digitalbank.demo.databinding.ComponentStateBinding

/** What to show when a list is empty. */
data class EmptySpec(
    val title: CharSequence,
    val text: CharSequence? = null,
    @DrawableRes val icon: Int = R.drawable.ic_inbox,
    val tone: Tone = Tone.PRIMARY,
    val actionText: CharSequence? = null,
    val onAction: (() -> Unit)? = null,
)

/**
 * Drives an included `component_state` (loading spinner / empty / error with retry) and hides [content] views
 * while it is shown.
 *
 * ```
 * private val state by lazy { StateView(binding.goalsState, binding.goalsList) }
 * state.render(uiState, EmptySpec(getString(R.string.goals_empty_title)), onRetry = viewModel::load)
 * ```
 */
class StateView(private val binding: ComponentStateBinding, private vararg val content: View) {

    fun showLoading() {
        setContentVisible(false)
        binding.root.isVisible = true
        binding.stateProgress.isVisible = true
        binding.stateMessage.root.isVisible = false
    }

    fun showContent() {
        binding.root.isVisible = false
        setContentVisible(true)
    }

    fun showEmpty(spec: EmptySpec) {
        setContentVisible(false)
        binding.root.isVisible = true
        binding.stateProgress.isVisible = false
        binding.stateMessage.root.isVisible = true
        binding.stateMessage.bindEmpty(spec)
    }

    fun showError(message: CharSequence, onRetry: (() -> Unit)?) {
        val context = binding.root.context
        showEmpty(
            EmptySpec(
                title = context.getString(R.string.state_error_title),
                text = message,
                icon = R.drawable.ic_error_outline,
                tone = Tone.DANGER,
                actionText = if (onRetry != null) context.getString(R.string.action_retry) else null,
                onAction = onRetry,
            ),
        )
    }

    /**
     * Renders a [UiState]: Loading → spinner (only when there is no content yet), Content → [onContent],
     * Empty → [empty], Error → message + retry.
     */
    fun <T> render(state: UiState<T>, empty: EmptySpec, onRetry: (() -> Unit)?, onContent: (T) -> Unit = {}) {
        when (state) {
            is UiState.Loading -> showLoading()
            is UiState.Content -> {
                showContent()
                onContent(state.data)
            }
            is UiState.Empty -> showEmpty(empty)
            is UiState.Error -> showError(state.message, onRetry)
        }
    }

    private fun setContentVisible(visible: Boolean) {
        content.forEach { it.isVisible = visible }
    }
}

/** Binds a `component_empty_state` (also usable stand-alone, e.g. "Coming soon" screens). */
fun ComponentEmptyStateBinding.bindEmpty(spec: EmptySpec) {
    emptyIcon.setImageResource(spec.icon)
    spec.tone.applyBubble(emptyIcon)
    emptyTitle.text = spec.title
    emptyText.text = spec.text
    emptyText.isVisible = !spec.text.isNullOrBlank()
    emptyAction.isVisible = spec.actionText != null && spec.onAction != null
    emptyAction.text = spec.actionText
    emptyAction.setOnClickListener { spec.onAction?.invoke() }
}
