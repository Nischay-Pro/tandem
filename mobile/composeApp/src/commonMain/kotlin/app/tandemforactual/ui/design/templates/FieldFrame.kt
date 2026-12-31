@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.design.templates

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.design.buttons.MIN_TOUCH_TARGET
import app.tandemforactual.ui.design.theme.TandemShapes
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.keyboardCrampsPage
import app.tandemforactual.ui.design.theme.tandemPalette

@Composable
internal fun FieldFrame(
    label: String,
    modifier: Modifier = Modifier,
    large: Boolean = false,
    minHeight: Dp? = null,
    verticalAlignment: Alignment.Vertical = Alignment.CenterVertically,
    onClickLabel: String? = null,
    onClick: (() -> Unit)? = null,
    horizontalArrangement: Arrangement.Horizontal = Arrangement.spacedBy(TandemSpacing.medium),
    focused: Boolean = false,
    compactEnd: Boolean = false,
    compactWhenCramped: Boolean = false,
    endsInButton: Boolean = false,
    content: @Composable RowScope.() -> Unit,
) {
    val palette = tandemPalette
    val shape = RoundedCornerShape(TandemShapes.medium)
    val cramped = compactWhenCramped && keyboardCrampsPage()
    val defaultHeight = if (large) 82.dp else 52.dp
    val resolvedMinHeight = minHeight ?: if (cramped) MIN_TOUCH_TARGET else defaultHeight
    val insets = fieldFrameInsets(large, compactEnd)
    // A button in a cramped field is as tall as the field may be.
    val vertical = if (cramped && endsInButton) 0.dp else insets.vertical
    Column(verticalArrangement = Arrangement.spacedBy(TandemSpacing.small)) {
        if (!cramped) FieldLabel(label)
        Row(
            modifier =
                modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = resolvedMinHeight)
                    .clip(shape)
                    .background(palette.surface)
                    .border(if (focused) 1.5.dp else 1.dp, if (focused) palette.accent else palette.outline, shape)
                    .then(
                        if (onClick != null) {
                            Modifier.clickable(role = Role.Button, onClickLabel = onClickLabel, onClick = onClick)
                        } else {
                            Modifier
                        },
                    ).padding(start = insets.start, end = insets.end, top = vertical, bottom = vertical),
            verticalAlignment = verticalAlignment,
            horizontalArrangement = horizontalArrangement,
        ) {
            content()
        }
    }
}

private class FieldFrameInsets(
    val start: Dp,
    val end: Dp,
    val vertical: Dp,
)

private fun fieldFrameInsets(
    large: Boolean,
    compactEnd: Boolean,
): FieldFrameInsets =
    when {
        large -> FieldFrameInsets(TandemSpacing.screen, TandemSpacing.screen, TandemSpacing.screen)
        compactEnd -> FieldFrameInsets(TandemSpacing.large, TandemSpacing.small, TandemSpacing.xxSmall)
        else -> FieldFrameInsets(TandemSpacing.large, TandemSpacing.large, TandemSpacing.medium)
    }
