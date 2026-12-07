package xyz.digitalbank.demo.ui.common

/** Screen state exposed by ViewModels (StateFlow<UiState<T>>) and rendered with [StateView]. */
sealed class UiState<out T> {
    object Loading : UiState<Nothing>()
    data class Content<out T>(val data: T, val refreshing: Boolean = false) : UiState<T>()
    object Empty : UiState<Nothing>()
    data class Error(val message: String) : UiState<Nothing>()

    val dataOrNull: T? get() = (this as? Content)?.data
}
