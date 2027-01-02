@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.design.theme

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.unit.dp
import kotlinx.cinterop.ExperimentalForeignApi
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSOperationQueue
import platform.UIKit.UIAccessibilityIsReduceMotionEnabled
import platform.UIKit.UIAccessibilityReduceMotionStatusDidChangeNotification

@Composable
@Suppress("ktlint:standard:function-naming")
internal actual fun TandemSystemBars(isDark: Boolean): Unit = Unit

@Composable
@Suppress("ktlint:standard:function-naming")
internal actual fun TandemBackHandler(
    enabled: Boolean,
    onBack: () -> Unit,
    onBackProgress: (progress: Float, direction: Float) -> Unit,
) {
    val currentOnBack = rememberUpdatedState(onBack)
    val entry = remember { IosBackHandlers.Entry(enabled) { currentOnBack.value() } }
    SideEffect { entry.enabled = enabled }
    DisposableEffect(entry) {
        IosBackHandlers.add(entry)
        onDispose { IosBackHandlers.remove(entry) }
    }
}

@Composable
@Suppress("ktlint:standard:function-naming")
internal actual fun systemReduceMotionEnabled(): Boolean = IosReduceMotion.enabled

private object IosReduceMotion {
    var enabled by mutableStateOf(UIAccessibilityIsReduceMotionEnabled())
        private set

    init {
        NSNotificationCenter.defaultCenter.addObserverForName(
            UIAccessibilityReduceMotionStatusDidChangeNotification,
            null,
            NSOperationQueue.mainQueue,
        ) { _ -> enabled = UIAccessibilityIsReduceMotionEnabled() }
    }
}

@OptIn(ExperimentalForeignApi::class)
internal actual fun Modifier.tandemEdgeBackGesture(
    enabled: Boolean,
    onBack: () -> Unit,
    onBackProgress: (progress: Float, direction: Float) -> Unit,
): Modifier =
    pointerInput(enabled) {
        if (!enabled) return@pointerInput
        val edgeWidth = 28.dp.toPx()
        val commitDistance = minOf(size.width * 0.3f, EDGE_BACK_COMMIT_DISTANCE.toPx())
        val flingVelocity = EDGE_BACK_FLING_VELOCITY.toPx()
        val touchSlop = viewConfiguration.touchSlop
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            if (down.position.x > edgeWidth) return@awaitEachGesture

            val drag = trackEdgeDrag(down, size.width.toFloat(), touchSlop, onBackProgress)
            if (drag != null && drag.commits(commitDistance, flingVelocity)) {
                onBackProgress(1f, 1f)
                onBack()
            } else {
                onBackProgress(0f, 1f)
            }
        }
    }

private class EdgeDrag(
    val dragged: Float,
    val velocity: VelocityTracker,
) {
    fun commits(
        commitDistance: Float,
        flingVelocity: Float,
    ): Boolean = dragged > 0f && (dragged >= commitDistance || velocity.calculateVelocity().x >= flingVelocity)
}

private fun isBackSwipe(
    horizontal: Float,
    vertical: Float,
): Boolean = horizontal > 0f && kotlin.math.abs(vertical) <= kotlin.math.abs(horizontal)

private suspend fun AwaitPointerEventScope.trackEdgeDrag(
    down: PointerInputChange,
    width: Float,
    touchSlop: Float,
    onBackProgress: (progress: Float, direction: Float) -> Unit,
): EdgeDrag? {
    var tracking = true
    var active = false
    var dragged = 0f
    val velocity = VelocityTracker()
    velocity.addPosition(down.uptimeMillis, down.position)
    while (tracking) {
        val event = awaitPointerEvent(PointerEventPass.Initial)
        val change = event.changes.firstOrNull { it.id == down.id } ?: break
        val horizontal = change.position.x - down.position.x
        val vertical = change.position.y - down.position.y
        if (!active && (kotlin.math.abs(horizontal) > touchSlop || kotlin.math.abs(vertical) > touchSlop)) {
            if (!isBackSwipe(horizontal, vertical)) return null
            active = true
        }
        velocity.addPosition(change.uptimeMillis, change.position)
        if (active) {
            dragged = horizontal
            onBackProgress((horizontal / width).coerceIn(0f, 1f), 1f)
            change.consume()
        }
        if (!change.pressed) tracking = false
    }
    return if (active) EdgeDrag(dragged, velocity) else null
}

private val EDGE_BACK_COMMIT_DISTANCE = 120.dp
private val EDGE_BACK_FLING_VELOCITY = 600.dp
