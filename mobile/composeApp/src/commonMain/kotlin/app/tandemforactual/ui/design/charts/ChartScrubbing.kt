@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.design.charts

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEventTimeoutCancellationException
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.unit.dp
import kotlin.math.abs

private const val SCRUB_LINE_DASH_PX = 6f

/**
 * Reports the finger's position while it presses and drags sideways along a chart, and how the touch ended.
 * A vertical drag goes to the page instead. With [holdToScrub] a chart that scrolls sideways keeps its swipe:
 * a tap still selects, and dragging scrubs only after a long press.
 */
@Composable
internal fun Modifier.chartScrubbing(
    key: Any?,
    holdToScrub: Boolean = false,
    onHold: () -> Unit = {},
    onScrub: (Offset) -> Unit,
    onEnd: (ChartScrubEnd) -> Unit,
): Modifier {
    val hold by rememberUpdatedState(onHold)
    val scrub by rememberUpdatedState(onScrub)
    val end by rememberUpdatedState(onEnd)
    return pointerInput(key, holdToScrub) {
        awaitEachGesture {
            val down = awaitFirstDown()
            if (holdToScrub) {
                val tapAt = awaitTapOrHold(down, viewConfiguration.longPressTimeoutMillis, viewConfiguration.touchSlop)
                when {
                    tapAt == null -> {
                        end(ChartScrubEnd.CANCEL)
                    }

                    tapAt.isSpecified -> {
                        scrub(tapAt)
                        end(ChartScrubEnd.TAP)
                    }

                    else -> {
                        hold()
                        scrub(down.position)
                        followHeldDrag(down, scrub)
                        end(ChartScrubEnd.DRAG)
                    }
                }
            } else {
                scrub(down.position)
                end(followSidewaysDrag(down, viewConfiguration.touchSlop, scrub))
            }
        }
    }
}

/** The lift position for a tap, [Offset.Unspecified] once the press is held long enough, or null when it moved away. */
private suspend fun AwaitPointerEventScope.awaitTapOrHold(
    down: PointerInputChange,
    timeoutMillis: Long,
    slop: Float,
): Offset? =
    try {
        withTimeout(timeoutMillis) { awaitLiftBeforeMoving(down, slop) }
    } catch (_: PointerEventTimeoutCancellationException) {
        Offset.Unspecified
    }

private suspend fun AwaitPointerEventScope.awaitLiftBeforeMoving(
    down: PointerInputChange,
    slop: Float,
): Offset? {
    while (true) {
        val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: return null
        if (change.isConsumed) return null
        if (!change.pressed) return change.position
        if ((change.position - down.position).getDistance() > slop) return null
    }
}

private suspend fun AwaitPointerEventScope.followHeldDrag(
    down: PointerInputChange,
    onScrub: (Offset) -> Unit,
) {
    while (true) {
        val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: return
        if (!change.pressed) return
        change.consume()
        onScrub(change.position)
    }
}

private suspend fun AwaitPointerEventScope.followSidewaysDrag(
    down: PointerInputChange,
    slop: Float,
    onScrub: (Offset) -> Unit,
): ChartScrubEnd {
    var horizontal = false
    var travel = Offset.Zero
    while (true) {
        val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: return ChartScrubEnd.CANCEL
        if (!change.pressed) return if (horizontal) ChartScrubEnd.DRAG else ChartScrubEnd.TAP
        if (change.isConsumed) return ChartScrubEnd.CANCEL
        if (!horizontal) {
            travel += change.positionChange()
            if (abs(travel.y) > slop && abs(travel.y) > abs(travel.x)) return ChartScrubEnd.CANCEL
            horizontal = abs(travel.x) > slop
        }
        if (horizontal) change.consume()
        onScrub(change.position)
    }
}

internal fun DrawScope.drawScrubLine(
    x: Float,
    color: Color,
) {
    drawLine(
        color,
        Offset(x, 0f),
        Offset(x, size.height),
        1.dp.toPx(),
        pathEffect = PathEffect.dashPathEffect(floatArrayOf(SCRUB_LINE_DASH_PX, SCRUB_LINE_DASH_PX)),
    )
}
