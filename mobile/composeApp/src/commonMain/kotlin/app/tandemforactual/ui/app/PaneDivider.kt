@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.app

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.core.MIN_PANE_WIDTH_DP
import app.tandemforactual.ui.core.PANE_DIVIDER_TAG
import app.tandemforactual.ui.design.feedback.HapticEvent
import app.tandemforactual.ui.design.feedback.rememberTandemHaptics
import app.tandemforactual.ui.design.theme.TandemLayout
import app.tandemforactual.ui.design.theme.TandemMotion
import app.tandemforactual.ui.design.theme.tandemMotionSpec
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.design.theme.tandemReduceMotion
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.pane_resize
import org.jetbrains.compose.resources.stringResource

/** The list pane's chosen share of the width both panes share, kept on this device; null keeps the default width. */
internal val LocalListPaneFraction = staticCompositionLocalOf<MutableState<Float?>?> { null }

/** How wide the list pane may be dragged: never narrower than a usable list, never squeezing the detail below its own minimum. */
internal fun listPaneWidthRange(containerWidthDp: Float): ClosedFloatingPointRange<Float> =
    MIN_PANE_WIDTH_DP..(containerWidthDp - TandemLayout.minDetailPaneWidth.value).coerceAtLeast(MIN_PANE_WIDTH_DP)

/** The list pane's width for a saved [fraction], or the default width when there is none, kept within its range. */
internal fun resizedListPaneWidth(
    fraction: Float?,
    containerWidthDp: Float,
): Float {
    val preferred = fraction?.takeIf { it.isFinite() && it > 0f }?.let { it * containerWidthDp } ?: listPaneWidth(containerWidthDp).value
    return preferred.coerceIn(listPaneWidthRange(containerWidthDp))
}

/** The share of [containerWidthDp] to save for a list pane dragged to [widthDp]. */
internal fun listPaneFraction(
    widthDp: Float,
    containerWidthDp: Float,
): Float = widthDp.coerceIn(listPaneWidthRange(containerWidthDp)) / containerWidthDp

/** How far a drag of [deltaPx] moves the list pane's edge, in dp; under right-to-left the list sits on the right. */
internal fun paneDragDeltaDp(
    deltaPx: Float,
    density: Float,
    rtl: Boolean,
): Float = (if (rtl) -deltaPx else deltaPx) / density

/** How much an arrow key widens the list pane, mirrored under right-to-left, or null for any other key. */
internal fun paneKeyStepDp(
    key: Key,
    rtl: Boolean,
): Float? {
    val step =
        when (key) {
            Key.DirectionLeft -> -PANE_KEY_STEP_DP
            Key.DirectionRight -> PANE_KEY_STEP_DP
            else -> return null
        }
    return if (rtl) -step else step
}

/** The pointer shown over the divider: a sideways resize arrow where the platform has one. */
internal expect val paneResizePointerIcon: PointerIcon

/**
 * An invisible strip over the line between the panes that drags it, with arrow keys and a screen reader's adjust action
 * doing the same. The line lights up while it's pointed at, focused or dragged.
 */
@Composable
internal fun PaneDivider(
    listWidthDp: Float,
    containerWidthDp: Float,
    onDrag: (Float) -> Unit,
    onResized: (Float) -> Unit,
) {
    val density = LocalDensity.current.density
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val range = listPaneWidthRange(containerWidthDp)
    val currentWidth by rememberUpdatedState(listWidthDp)
    var dragged by remember { mutableFloatStateOf(listWidthDp) }
    val interactions = remember { MutableInteractionSource() }
    val hovered by interactions.collectIsHoveredAsState()
    val focused by interactions.collectIsFocusedAsState()
    val dragging by interactions.collectIsDraggedAsState()
    val active = hovered || focused || dragging
    val glow by animateFloatAsState(if (active) 1f else 0f, tandemMotionSpec(tandemReduceMotion, TandemMotion.COLOR_MILLIS))
    val haptics = rememberTandemHaptics()
    val accent = tandemPalette.accent
    val label = stringResource(Res.string.pane_resize)
    Box(
        Modifier
            .width(PANE_HANDLE_WIDTH)
            .fillMaxHeight()
            .testTag(PANE_DIVIDER_TAG)
            .pointerHoverIcon(paneResizePointerIcon)
            .hoverable(interactions)
            .draggable(
                state =
                    rememberDraggableState { delta ->
                        val next = (dragged + paneDragDeltaDp(delta, density, rtl)).coerceIn(range)
                        val atEdge = next == range.start || next == range.endInclusive
                        if (atEdge && next != dragged) haptics.perform(HapticEvent.THRESHOLD)
                        dragged = next
                        onDrag(next)
                    },
                orientation = Orientation.Horizontal,
                interactionSource = interactions,
                onDragStarted = { dragged = currentWidth },
                onDragStopped = { onResized(dragged) },
            ).onKeyEvent { event ->
                val step = paneKeyStepDp(event.key, rtl) ?: return@onKeyEvent false
                if (event.type == KeyEventType.KeyDown) onResized((currentWidth + step).coerceIn(range))
                true
            }.focusable(interactionSource = interactions)
            .semantics {
                contentDescription = label
                progressBarRangeInfo = ProgressBarRangeInfo(listWidthDp, range)
                setProgress { target ->
                    onResized(target.coerceIn(range))
                    true
                }
            }.drawBehind {
                if (glow > 0f) {
                    val line = 2.dp.toPx()
                    drawRect(accent, Offset((size.width - line) / 2, 0f), Size(line, size.height), alpha = glow)
                }
            },
    )
}

internal val PANE_HANDLE_WIDTH = 12.dp
private const val PANE_KEY_STEP_DP = 24f
