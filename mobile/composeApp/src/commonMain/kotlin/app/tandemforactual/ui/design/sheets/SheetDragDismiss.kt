package app.tandemforactual.ui.design.sheets

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.dismiss
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Velocity
import app.tandemforactual.ui.design.feedback.HapticEvent
import app.tandemforactual.ui.design.feedback.TandemHaptics
import app.tandemforactual.ui.design.feedback.rememberTandemHaptics
import app.tandemforactual.ui.design.theme.tandemReduceMotion
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

private const val DISMISS_FRACTION = 0.3f
private const val FLING_VELOCITY = 1_500f
private const val FLING_MIN_FRACTION = 0.08f
private const val DISMISS_ANSWER_MILLIS = 150L

/** A drag past [DISMISS_FRACTION] of the sheet closes it, and so does a fast downward fling once it has moved a little. */
internal fun sheetDragDismisses(
    offset: Float,
    velocity: Float,
    height: Int,
): Boolean =
    height > 0 &&
        offset > 0f &&
        (
            (offset > height * DISMISS_FRACTION && velocity > -FLING_VELOCITY) ||
                (velocity > FLING_VELOCITY && offset > height * FLING_MIN_FRACTION)
        )

/** How far a sheet is pulled down, shared by the sheet and the backdrop that fades with it. */
@Stable
internal class SheetDragState {
    var offset by mutableFloatStateOf(0f)
        private set
    var height by mutableIntStateOf(0)
    private var settling: Job? = null

    val fraction: Float get() = if (height > 0) (offset / height).coerceIn(0f, 1f) else 0f

    fun reset() {
        settling?.cancel()
        offset = 0f
    }

    fun drag(
        delta: Float,
        haptics: TandemHaptics,
    ): Float {
        settling?.cancel()
        settling = null
        val before = offset
        val next = (before + delta).coerceAtLeast(0f)
        val wasPast = sheetDragDismisses(before, 0f, height)
        val isPast = sheetDragDismisses(next, 0f, height)
        if (wasPast != isPast) haptics.perform(if (isPast) HapticEvent.THRESHOLD else HapticEvent.SELECTION)
        offset = next
        return next - before
    }

    /** Closes the sheet when the drag went far or fast enough, or springs it back, also when the screen keeps it open. */
    fun release(
        velocity: Float,
        scope: CoroutineScope,
        reduceMotion: Boolean,
        onDismissRequest: () -> Unit,
        shown: () -> Boolean,
    ) {
        if (offset <= 0f) return
        settling?.cancel()
        settling =
            scope.launch {
                if (sheetDragDismisses(offset, velocity, height)) {
                    onDismissRequest()
                    if (withTimeoutOrNull(DISMISS_ANSWER_MILLIS) { snapshotFlow(shown).first { !it } } != null) return@launch
                }
                val spec = if (reduceMotion) snap<Float>() else spring<Float>(Spring.DampingRatioNoBouncy, Spring.StiffnessMediumLow)
                animate(offset, 0f, velocity, spec) { value, _ -> offset = value }
            }
    }
}

/**
 * Lets a sheet be pulled down to close: it follows the finger, an inner list scrolls first and hands a pull at its top
 * to the sheet, and screen readers get the same dismiss action.
 */
@Composable
internal fun Modifier.sheetDragToDismiss(
    state: SheetDragState,
    onDismissRequest: () -> Unit,
    shown: () -> Boolean,
): Modifier {
    val scope = rememberCoroutineScope()
    val haptics = rememberTandemHaptics()
    val reduceMotion = tandemReduceMotion
    val currentDismiss by rememberUpdatedState(onDismissRequest)
    val currentShown by rememberUpdatedState(shown)
    val currentHaptics by rememberUpdatedState(haptics)
    val release = { velocity: Float -> state.release(velocity, scope, reduceMotion, currentDismiss, currentShown) }
    val currentRelease by rememberUpdatedState(release)
    val connection =
        remember(state) {
            object : NestedScrollConnection {
                override fun onPreScroll(
                    available: Offset,
                    source: NestedScrollSource,
                ): Offset {
                    if (source != NestedScrollSource.UserInput || available.y >= 0f || state.offset <= 0f) return Offset.Zero
                    return Offset(0f, state.drag(available.y, currentHaptics))
                }

                override fun onPostScroll(
                    consumed: Offset,
                    available: Offset,
                    source: NestedScrollSource,
                ): Offset {
                    if (source != NestedScrollSource.UserInput || available.y <= 0f) return Offset.Zero
                    return Offset(0f, state.drag(available.y, currentHaptics))
                }

                override suspend fun onPreFling(available: Velocity): Velocity {
                    if (state.offset <= 0f) return Velocity.Zero
                    currentRelease(available.y)
                    return available
                }
            }
        }
    return this
        .onSizeChanged { state.height = it.height }
        .offset { IntOffset(0, state.offset.roundToInt()) }
        .nestedScroll(connection)
        .draggable(
            state = rememberDraggableState { delta -> state.drag(delta, currentHaptics) },
            orientation = Orientation.Vertical,
            onDragStopped = { velocity -> currentRelease(velocity) },
        ).semantics {
            dismiss {
                currentDismiss()
                true
            }
        }
}
