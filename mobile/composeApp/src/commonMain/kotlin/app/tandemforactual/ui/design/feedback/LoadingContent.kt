@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.design.feedback

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import app.tandemforactual.ui.design.rows.SkeletonRows
import app.tandemforactual.ui.design.theme.TandemMotion
import app.tandemforactual.ui.design.theme.tandemFadeEnter
import app.tandemforactual.ui.design.theme.tandemFadeExit
import app.tandemforactual.ui.design.theme.tandemReduceMotion
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.loading_content_failed
import org.jetbrains.compose.resources.stringResource

/** What a screen that loads its data has to show. */
internal sealed interface LoadState<out T> {
    data object Loading : LoadState<Nothing>

    data object Empty : LoadState<Nothing>

    data class Error(
        val message: String,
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

/** Which slot a [LoadState] fills; a change of slot crossfades, a new value in the same slot doesn't. */
internal val LoadState<*>.slot: Int
    get() =
        when (this) {
            LoadState.Loading -> 0
            LoadState.Empty -> 1
            is LoadState.Error -> 2
            is LoadState.Ready -> 3
        }

/**
 * Shows [state]'s slot, crossfading from skeleton to content, empty or error instead of cutting between them. The error
 * message is for logs; the default error slot shows plain words instead.
 */
@Composable
internal fun <T> LoadingContent(
    state: LoadState<T>,
    modifier: Modifier = Modifier,
    loading: @Composable () -> Unit = { SkeletonRows() },
    empty: @Composable () -> Unit = {},
    error: @Composable (message: String) -> Unit = { ErrorState(stringResource(Res.string.loading_content_failed), onRetry = null) },
    content: @Composable (T) -> Unit,
) {
    val reduceMotion = tandemReduceMotion
    AnimatedContent(
        targetState = state,
        modifier = modifier,
        contentAlignment = Alignment.TopStart,
        transitionSpec = {
            tandemFadeEnter(reduceMotion, TandemMotion.REVEAL_MILLIS) togetherWith
                tandemFadeExit(reduceMotion, TandemMotion.CROSSFADE_MILLIS)
        },
        contentKey = { it.slot },
        label = "tandem-loading-content",
    ) { shown ->
        when (shown) {
            LoadState.Loading -> loading()
            LoadState.Empty -> empty()
            is LoadState.Error -> error(shown.message)
            is LoadState.Ready -> content(shown.value)
        }
    }
}
