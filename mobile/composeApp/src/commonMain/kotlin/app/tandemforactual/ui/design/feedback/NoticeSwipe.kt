package app.tandemforactual.ui.design.feedback

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import app.tandemforactual.ui.design.theme.tandemReduceMotion
import kotlin.math.abs
import kotlin.math.sign

private const val NOTICE_DISMISS_FRACTION = 0.35f
private const val NOTICE_FLING_VELOCITY = 1_500f
private const val NOTICE_FLING_MIN_FRACTION = 0.1f

/** A sideways drag past [NOTICE_DISMISS_FRACTION] of the notice clears it, and so does a fast fling once it has moved a little. */
internal fun noticeSwipeDismisses(
    offset: Float,
    velocity: Float,
    width: Int,
): Boolean {
    if (width <= 0 || offset == 0f) return false
    val distance = abs(offset)
    val towards = velocity * offset.sign
    return (distance > width * NOTICE_DISMISS_FRACTION && towards > -NOTICE_FLING_VELOCITY) ||
        (towards > NOTICE_FLING_VELOCITY && distance > width * NOTICE_FLING_MIN_FRACTION)
}

/**
 * Lets a floating notice be swiped away either side: it follows the finger and fades as it goes, then slides off and
 * calls [onDismiss], or springs back. Screen readers keep the notice's own close button. It stays put unless [enabled].
 */
@Composable
internal fun Modifier.swipeToDismissNotice(
    enabled: Boolean = true,
    onDismiss: () -> Unit,
): Modifier {
    val haptics = rememberTandemHaptics()
    val reduceMotion = tandemReduceMotion
    var offset by remember { mutableFloatStateOf(0f) }
    var width by remember { mutableIntStateOf(0) }
    val currentOnDismiss by rememberUpdatedState(onDismiss)
    val past = { value: Float -> noticeSwipeDismisses(value, 0f, width) }
    return this
        .onSizeChanged { width = it.width }
        .graphicsLayer {
            translationX = offset
            alpha = if (width > 0) (1f - abs(offset) / width).coerceIn(0f, 1f) else 1f
        }.draggable(
            orientation = Orientation.Horizontal,
            enabled = enabled,
            state =
                rememberDraggableState { delta ->
                    val before = offset
                    val next = before + delta
                    if (past(before) != past(next)) haptics.perform(if (past(next)) HapticEvent.THRESHOLD else HapticEvent.SELECTION)
                    offset = next
                },
            onDragStopped = { velocity ->
                val spec = if (reduceMotion) snap<Float>() else spring<Float>(Spring.DampingRatioNoBouncy, Spring.StiffnessMediumLow)
                if (noticeSwipeDismisses(offset, velocity, width)) {
                    val target = width * if (offset < 0f) -1f else 1f
                    animate(offset, target, velocity, spec) { value, _ -> offset = value }
                    currentOnDismiss()
                } else {
                    animate(offset, 0f, velocity, spec) { value, _ -> offset = value }
                }
            },
        )
}
