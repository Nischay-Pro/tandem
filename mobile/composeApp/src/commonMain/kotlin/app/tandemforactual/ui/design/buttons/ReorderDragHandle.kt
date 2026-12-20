@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.design.buttons

import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.DraggableState
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableFloatState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.design.feedback.HapticEvent
import app.tandemforactual.ui.design.feedback.rememberTandemHaptics
import app.tandemforactual.ui.design.inputs.pointerHighlight
import app.tandemforactual.ui.design.theme.TandemIconSize
import app.tandemforactual.ui.design.theme.TandemShapes
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.design.theme.tandemReduceMotion
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.reorder_description
import app.tandemforactual.ui.generated.resources.reorder_item
import app.tandemforactual.ui.generated.resources.reorder_move_down
import app.tandemforactual.ui.generated.resources.reorder_move_up
import com.composables.icons.lucide.GripVertical
import com.composables.icons.lucide.Lucide
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun ReorderDragHandle(
    itemName: String = stringResource(Res.string.reorder_item),
    enabled: Boolean,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onDragStarted: (() -> Unit)? = null,
    onDragBy: ((Float) -> Unit)? = null,
    onDragStopped: (() -> Unit)? = null,
) {
    val density = LocalDensity.current
    val stepPixels = with(density) { 52.dp.toPx() }
    val latestMoveUp by rememberUpdatedState(onMoveUp)
    val latestMoveDown by rememberUpdatedState(onMoveDown)
    val latestOnDragStarted by rememberUpdatedState(onDragStarted)
    val latestOnDragStopped by rememberUpdatedState(onDragStopped)
    val dragDistance = remember { mutableFloatStateOf(0f) }
    val haptics = rememberTandemHaptics()
    val dragState =
        rememberReorderDragState(
            stepPixels = stepPixels,
            dragDistance = dragDistance,
            canMoveUp = canMoveUp,
            canMoveDown = canMoveDown,
            onMoveUp = onMoveUp,
            onMoveDown = onMoveDown,
            onDragBy = onDragBy,
        )
    val actionList =
        reorderAccessibilityActions(
            stringResource(Res.string.reorder_move_up, itemName),
            stringResource(Res.string.reorder_move_down, itemName),
            enabled,
            canMoveUp,
            canMoveDown,
            { latestMoveUp() },
            { latestMoveDown() },
        )
    val description = stringResource(Res.string.reorder_description, itemName)
    val reorderSemantics =
        Modifier.semantics(mergeDescendants = true) {
            contentDescription = description
            customActions = actionList
        }
    val handleModifier =
        Modifier
            .size(MIN_TOUCH_TARGET)
            .clip(RoundedCornerShape(TandemShapes.medium))
            .then(reorderSemantics)
            .pointerHighlight(tandemPalette.text, RoundedCornerShape(TandemShapes.medium), tandemReduceMotion, enabled)
            .reorderKeyboardActions(enabled, canMoveUp, canMoveDown, { latestMoveUp() }, { latestMoveDown() })
            .draggable(
                orientation = Orientation.Vertical,
                state = dragState,
                enabled = enabled && (canMoveUp || canMoveDown),
                onDragStarted = {
                    dragDistance.floatValue = 0f
                    haptics.perform(HapticEvent.LONG_PRESS)
                    latestOnDragStarted?.invoke()
                },
                onDragStopped = {
                    dragDistance.floatValue = 0f
                    latestOnDragStopped?.invoke()
                },
            )
    Box(modifier = handleModifier, contentAlignment = Alignment.Center) {
        Icon(Lucide.GripVertical, contentDescription = null, modifier = Modifier.size(TandemIconSize.medium), tint = tandemPalette.muted)
    }
}

@Composable
private fun rememberReorderDragState(
    stepPixels: Float,
    dragDistance: MutableFloatState,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onDragBy: ((Float) -> Unit)?,
): DraggableState {
    val latestMoveUp by rememberUpdatedState(onMoveUp)
    val latestMoveDown by rememberUpdatedState(onMoveDown)
    val latestOnDragBy by rememberUpdatedState(onDragBy)
    val latestCanMoveUp by rememberUpdatedState(canMoveUp)
    val latestCanMoveDown by rememberUpdatedState(canMoveDown)
    return rememberDraggableState { delta ->
        val dragHandler = latestOnDragBy
        if (dragHandler != null) {
            dragHandler(delta)
        } else {
            dragDistance.floatValue += delta
            if (dragDistance.floatValue >= stepPixels && latestCanMoveDown) {
                latestMoveDown()
                dragDistance.floatValue -= stepPixels
            }
            if (dragDistance.floatValue <= -stepPixels && latestCanMoveUp) {
                latestMoveUp()
                dragDistance.floatValue += stepPixels
            }
            if (isPastLastStep(dragDistance.floatValue, latestCanMoveUp, latestCanMoveDown)) {
                dragDistance.floatValue = 0f
            }
        }
    }
}

private fun isPastLastStep(
    distance: Float,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
): Boolean = (!canMoveDown && distance > 0f) || (!canMoveUp && distance < 0f)

private fun Modifier.reorderKeyboardActions(
    enabled: Boolean,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
): Modifier =
    onKeyEvent { event ->
        if (!enabled || event.type != KeyEventType.KeyDown) {
            false
        } else {
            when (event.key) {
                Key.DirectionUp -> canMoveUp.also { if (it) onMoveUp() }
                Key.DirectionDown -> canMoveDown.also { if (it) onMoveDown() }
                else -> false
            }
        }
    }.focusable(enabled = enabled && (canMoveUp || canMoveDown))

private fun reorderAccessibilityActions(
    moveUpLabel: String,
    moveDownLabel: String,
    enabled: Boolean,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    latestMoveUp: () -> Unit,
    latestMoveDown: () -> Unit,
): List<CustomAccessibilityAction> =
    buildList {
        if (enabled && canMoveUp) {
            add(
                CustomAccessibilityAction(moveUpLabel) {
                    latestMoveUp()
                    true
                },
            )
        }
        if (enabled && canMoveDown) {
            add(
                CustomAccessibilityAction(moveDownLabel) {
                    latestMoveDown()
                    true
                },
            )
        }
    }
