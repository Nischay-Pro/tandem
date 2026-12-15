@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.design.feedback

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import app.tandemforactual.ui.design.rows.SkeletonRows
import app.tandemforactual.ui.design.theme.TandemMotion
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.tandemFadeEnter
import app.tandemforactual.ui.design.theme.tandemFadeExit
import app.tandemforactual.ui.design.theme.tandemReduceMotion
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.loading_content_failed
import org.jetbrains.compose.resources.stringResource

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
 * Shows [state]'s slot, crossfading from skeleton to content, empty or error instead of cutting between them. Content
 * that emits several cards stacks them, since the crossfade's own layout would draw them over each other.
 */
@Composable
internal fun <T> LoadingContent(
    state: LoadState<T>,
    modifier: Modifier = Modifier,
    loading: @Composable () -> Unit = { SkeletonRows() },
    empty: @Composable () -> Unit = {},
    error: @Composable () -> Unit = { ErrorState(stringResource(Res.string.loading_content_failed), onRetry = null) },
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
            is LoadState.Error -> error()
            is LoadState.Ready -> Column(verticalArrangement = Arrangement.spacedBy(TandemSpacing.large)) { content(shown.value) }
        }
    }
}
