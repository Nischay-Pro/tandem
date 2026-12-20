@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.design.buttons

import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset
import app.tandemforactual.ui.design.feedback.TandemLoadingIndicator
import app.tandemforactual.ui.design.inputs.pointerHighlight
import app.tandemforactual.ui.design.theme.TandemIconSize
import app.tandemforactual.ui.design.theme.TandemMotion
import app.tandemforactual.ui.design.theme.TandemPalette
import app.tandemforactual.ui.design.theme.tandemMotionSpec
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.design.theme.tandemReduceMotion
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.common_close
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.X
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun TandemIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClickLabel: String = contentDescription,
    modifier: Modifier = Modifier,
    sizeDp: Int = 44,
    iconSizeDp: Int = 22,
    enabled: Boolean = true,
    loading: Boolean = false,
    tint: Color? = null,
    containerColor: Color? = null,
    hoveredContainerColor: Color? = null,
    shape: Shape = CircleShape,
    borderColor: Color? = null,
    modalClose: Boolean = icon == Lucide.X && contentDescription == stringResource(Res.string.common_close),
    onClick: () -> Unit,
) {
    val palette = tandemPalette
    val chrome = iconButtonChrome(palette, modalClose, IconButtonChrome(containerColor, hoveredContainerColor, borderColor))
    val interactionSource = remember { MutableInteractionSource() }
    val hovered by interactionSource.collectIsHoveredAsState()
    val focused by interactionSource.collectIsFocusedAsState()
    val pressed by interactionSource.collectIsPressedAsState()
    val backgroundTarget = chrome.backgroundFor(highlighted = hovered || pressed)
    val animatedContainerColor by
        animateColorAsState(
            targetValue = backgroundTarget ?: Color.Transparent,
            animationSpec = tandemMotionSpec(tandemReduceMotion, TandemMotion.COLOR_MILLIS),
            label = "icon-button-background",
        )
    Box(
        modifier =
            modifier
                .sizeIn(minWidth = MIN_TOUCH_TARGET, minHeight = MIN_TOUCH_TARGET)
                .semantics(mergeDescendants = true) {
                    this.contentDescription = contentDescription
                    if (loading) progressBarRangeInfo = ProgressBarRangeInfo.Indeterminate
                }.then(if (enabled && !loading) Modifier.pointerHoverIcon(PointerIcon.Hand) else Modifier)
                .clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    enabled = enabled && !loading,
                    role = Role.Button,
                    onClickLabel = onClickLabel,
                    onClick = onClick,
                ),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(sizeDp.dp)
                .clip(shape)
                .then(if (chrome.fills) Modifier.background(animatedContainerColor) else Modifier)
                .hoverable(interactionSource)
                .pointerHighlight(palette.text, shape, tandemReduceMotion, enabled && chrome.hoveredContainer == null)
                .then(chrome.border?.let { Modifier.border(1.dp, it, shape) } ?: Modifier)
                .then(if (focused) Modifier.border(2.dp, palette.outline, shape) else Modifier)
                .indication(interactionSource, LocalIndication.current),
            contentAlignment = Alignment.Center,
        ) {
            IconButtonGlyph(icon, iconSizeDp, loading, iconTint(tint, enabled, palette), tint ?: palette.accent)
        }
    }
}

private class IconButtonChrome(
    val container: Color?,
    val hoveredContainer: Color?,
    val border: Color?,
) {
    val fills: Boolean get() = container != null || hoveredContainer != null

    fun backgroundFor(highlighted: Boolean): Color? = if (highlighted && hoveredContainer != null) hoveredContainer else container
}

private fun iconTint(
    tint: Color?,
    enabled: Boolean,
    palette: TandemPalette,
): Color {
    val baseTint = tint ?: palette.text
    return if (enabled) baseTint else baseTint.copy(alpha = 0.38f)
}

private fun iconButtonChrome(
    palette: TandemPalette,
    modalClose: Boolean,
    requested: IconButtonChrome,
): IconButtonChrome {
    val closeHoverColor = if (palette.surface.luminance() < 0.5f) palette.border else palette.surface
    return IconButtonChrome(
        container = requested.container ?: palette.raised.takeIf { modalClose },
        hoveredContainer = requested.hoveredContainer ?: closeHoverColor.takeIf { modalClose },
        border = requested.border ?: palette.border.copy(alpha = 0.56f).takeIf { modalClose },
    )
}

/** The button's icon, or a spinner in its place while the action runs. */
@Composable
private fun IconButtonGlyph(
    icon: ImageVector,
    iconSizeDp: Int,
    loading: Boolean,
    tint: Color,
    loadingTint: Color,
) {
    Crossfade(
        targetState = loading,
        animationSpec = tandemMotionSpec(tandemReduceMotion, TandemMotion.CONTROL_MILLIS),
        label = "icon-button-loading",
    ) { showsProgress ->
        if (showsProgress) {
            TandemLoadingIndicator(Modifier.size((iconSizeDp - 2).dp), loadingTint, 2.dp)
        } else {
            Icon(icon, contentDescription = null, modifier = Modifier.size(iconSizeDp.dp), tint = tint)
        }
    }
}

/**
 * Icon buttons at the end of a row or field, drawn with [TandemIconSize.medium] glyphs. Their touch targets reach past
 * the buttons' own space into the row's padding, so the last glyph ends on the same edge as the chevrons and values
 * around it and the row keeps its usual height. Pass [inRow] false when they sit on a line of their own.
 */
@Composable
internal fun TrailingIconButtons(
    modifier: Modifier = Modifier,
    inRow: Boolean = true,
    content: @Composable RowScope.() -> Unit,
) {
    Row(modifier.trailingTouchTargets(inRow), verticalAlignment = Alignment.CenterVertically, content = content)
}

private fun Modifier.trailingTouchTargets(inRow: Boolean): Modifier =
    layout { measurable, constraints ->
        val overhang = ((MIN_TOUCH_TARGET - TandemIconSize.medium) / 2).roundToPx()
        val horizontal = overhang * 2
        val vertical = if (inRow) horizontal else 0
        val placeable = measurable.measure(constraints.offset(horizontal = horizontal, vertical = vertical))
        layout(constraints.constrainWidth(placeable.width - horizontal), constraints.constrainHeight(placeable.height - vertical)) {
            placeable.place(-overhang, -vertical / 2)
        }
    }

/** A [TandemIconButton] sized for [TrailingIconButtons]. */
@Composable
internal fun TrailingIconButton(
    icon: ImageVector,
    contentDescription: String,
    tint: Color? = null,
    onClick: () -> Unit,
) {
    TandemIconButton(icon, contentDescription, iconSizeDp = TandemIconSize.medium.value.toInt(), tint = tint, onClick = onClick)
}
