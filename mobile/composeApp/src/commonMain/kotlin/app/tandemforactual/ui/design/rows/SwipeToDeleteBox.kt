@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.design.rows

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import app.tandemforactual.ui.core.MILLIS_PER_SECOND
import app.tandemforactual.ui.design.feedback.HapticEvent
import app.tandemforactual.ui.design.feedback.rememberTandemHaptics
import app.tandemforactual.ui.design.theme.TandemIconSize
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.swipe_delete
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Trash2
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import org.jetbrains.compose.resources.stringResource

private const val DELETE_THRESHOLD = 0.4f
private const val FLING_VELOCITY = 1_800f
private const val FLING_MIN_DISTANCE = 0.2f
private const val RESTORE_AFTER_MILLIS = 4 * MILLIS_PER_SECOND

/**
 * Swipe the row left to delete it; screen readers get the same action as a custom action. While [held] the swiped row
 * stays off-screen, and it slides back as soon as [held] turns false.
 */
@Composable
internal fun SwipeToDeleteBox(
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
    held: Boolean = false,
    content: @Composable (Modifier) -> Unit,
) {
    val palette = tandemPalette
    val haptics = rememberTandemHaptics()
    val settle = remember { Animatable(0f) }
    var dragOffset by remember { mutableFloatStateOf(0f) }
    var settling by remember { mutableStateOf(false) }
    var width by remember { mutableIntStateOf(0) }
    val currentHeld by rememberUpdatedState(held)
    val currentOnDelete by rememberUpdatedState(onDelete)
    val past = { value: Float -> width > 0 && -value > width * DELETE_THRESHOLD }
    val shown = { if (settling) settle.value else dragOffset }
    val revealed by remember { derivedStateOf { shown() < 0f } }
    val deleteLabel = stringResource(Res.string.swipe_delete)
    val deleteAction =
        CustomAccessibilityAction(deleteLabel) {
            if (currentHeld || settling) false else currentOnDelete().let { true }
        }
    val deleteActions = if (held || settling) emptyList() else listOf(deleteAction)
    Box(
        modifier.onSizeChanged { width = it.width },
    ) {
        if (revealed) SwipeDeleteBackground(deleteLabel, Modifier.matchParentSize())
        Box(
            Modifier
                .offset { IntOffset(shown().roundToInt(), 0) }
                .background(palette.background)
                .draggable(
                    orientation = Orientation.Horizontal,
                    state =
                        rememberDraggableState { delta ->
                            if (!settling) {
                                val next = (dragOffset + delta).coerceIn(-width.toFloat(), 0f)
                                if (past(dragOffset) != past(next)) {
                                    haptics.perform(if (past(next)) HapticEvent.THRESHOLD else HapticEvent.SELECTION)
                                }
                                dragOffset = next
                            }
                        },
                    onDragStarted = {
                        if (settling) {
                            settle.stop()
                            dragOffset = settle.value
                            settling = false
                        }
                    },
                    onDragStopped = { velocity ->
                        settle.snapTo(dragOffset)
                        settling = true
                        try {
                            settleSwipe(settle, swipeDeletes(dragOffset, velocity, width), width, onDelete) { currentHeld }
                            dragOffset = 0f
                        } finally {
                            settling = false
                        }
                    },
                ),
        ) { content(Modifier.semantics { customActions = deleteActions }) }
    }
}

@Composable
private fun SwipeDeleteBackground(
    label: String,
    modifier: Modifier,
) {
    val palette = tandemPalette
    Row(
        modifier.background(palette.negative).padding(end = TandemSpacing.large),
        horizontalArrangement = Arrangement.spacedBy(TandemSpacing.small, Alignment.End),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Lucide.Trash2, null, Modifier.size(TandemIconSize.medium), tint = palette.negativeContent)
        Text(label, color = palette.negativeContent, fontSize = TandemTypography.compactBody, fontWeight = FontWeight.SemiBold)
    }
}

/** Holds while the screen asks before deleting; when it doesn't ask, the row comes back after a pause. */
private suspend fun settleSwipe(
    settle: Animatable<Float, AnimationVector1D>,
    deletes: Boolean,
    width: Int,
    onDelete: () -> Unit,
    held: () -> Boolean,
) {
    if (deletes) {
        settle.animateTo(-width.toFloat())
        onDelete()
        awaitDeleteAnswer(held)
    }
    settle.animateTo(0f)
}

private suspend fun awaitDeleteAnswer(held: () -> Boolean) {
    val asked = withTimeoutOrNull(RESTORE_AFTER_MILLIS) { snapshotFlow(held).first { it } } != null
    if (asked) snapshotFlow(held).first { !it }
}

/** A drag past the threshold deletes, and so does a fast fling, but only once it has also moved a fifth of the row. */
internal fun swipeDeletes(
    offset: Float,
    velocity: Float,
    width: Int,
): Boolean =
    width > 0 &&
        (-offset > width * DELETE_THRESHOLD || (velocity < -FLING_VELOCITY && -offset > width * FLING_MIN_DISTANCE))
