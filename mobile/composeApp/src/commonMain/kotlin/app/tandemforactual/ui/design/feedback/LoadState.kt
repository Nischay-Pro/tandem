package app.tandemforactual.ui.design.feedback

/** What a screen that loads its data has to show. */
internal sealed interface LoadState<out T> {
    data object Loading : LoadState<Nothing>

    data object Empty : LoadState<Nothing>

    /** [cause] is kept for logs and tests; error slots show their own words, never its message. */
    data class Error(
        val cause: Throwable,
    ) : LoadState<Nothing>

    data class Ready<T>(
        val value: T,
    ) : LoadState<T>

    companion object {
        /** Loading while [value] is null, empty when [isEmpty] says so, ready otherwise. */
        fun <T : Any> of(
            value: T?,
            isEmpty: (T) -> Boolean = { false },
        ): LoadState<T> =
            when {
                value == null -> Loading
                isEmpty(value) -> Empty
                else -> Ready(value)
            }
    }
}
