@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.design.feedback

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.LayoutDirection
import app.tandemforactual.ui.core.NOTICE_COUNTDOWN_REDUCED_STEPS
import app.tandemforactual.ui.core.NOTICE_COUNTDOWN_TAG
import app.tandemforactual.ui.core.NOTICE_UNTIMED_MILLIS
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.design.theme.tandemReduceMotion
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** How much of a temporary notice's time has run; it only counts while the notice isn't paused, and never when [untimed]. */
@Stable
internal class NoticeCountdown(
    val timeoutMillis: Long,
) {
    val untimed: Boolean = timeoutMillis >= NOTICE_UNTIMED_MILLIS

    var elapsedMillis by mutableLongStateOf(0L)
        internal set

    val remainingFraction: Float
        get() =
            when {
                untimed -> 1f
                timeoutMillis > 0 -> (1f - elapsedMillis.toFloat() / timeoutMillis).coerceIn(0f, 1f)
                else -> 0f
            }
}

/**
 * Counts [timeoutMillis] down and then calls [onTimeout], holding still while [paused] and carrying on where it
 * stopped. With reduced motion it advances in a few steps instead of every frame; an untimed notice never ticks.
 */
@Composable
internal fun rememberNoticeCountdown(
    timeoutMillis: Long,
    paused: Boolean,
    onTimeout: () -> Unit,
): NoticeCountdown {
    val countdown = remember(timeoutMillis) { NoticeCountdown(timeoutMillis) }
    val reduceMotion = tandemReduceMotion
    val currentOnTimeout by rememberUpdatedState(onTimeout)
    LaunchedEffect(countdown, paused, reduceMotion) {
        if (paused || countdown.untimed) return@LaunchedEffect
        val from = countdown.elapsedMillis
        val ticker = launch { if (reduceMotion) countdown.step() else countdown.follow(from) }
        delay(timeoutMillis - from)
        ticker.cancel()
        countdown.elapsedMillis = timeoutMillis
        currentOnTimeout()
    }
    return countdown
}

private suspend fun NoticeCountdown.follow(from: Long) {
    val start = withFrameMillis { it }
    while (true) {
        val now = withFrameMillis { it }
        elapsedMillis = (from + now - start).coerceAtMost(timeoutMillis)
    }
}

private suspend fun NoticeCountdown.step() {
    val step = (timeoutMillis / NOTICE_COUNTDOWN_REDUCED_STEPS).coerceAtLeast(1)
    while (true) {
        delay(step)
        elapsedMillis = (elapsedMillis + step).coerceAtMost(timeoutMillis)
    }
}

/** A thin bar along a notice's bottom edge that empties as [countdown] runs; screen readers skip it. */
@Composable
internal fun NoticeCountdownBar(
    countdown: NoticeCountdown,
    modifier: Modifier = Modifier,
) {
    val color = tandemPalette.accent
    Box(
        modifier
            .testTag(NOTICE_COUNTDOWN_TAG)
            .fillMaxWidth()
            .height(TandemSpacing.xxSmall)
            .drawBehind {
                val width = size.width * countdown.remainingFraction
                val start = if (layoutDirection == LayoutDirection.Rtl) size.width - width else 0f
                drawRect(color, topLeft = Offset(start, 0f), size = Size(width, size.height))
            },
    )
}
