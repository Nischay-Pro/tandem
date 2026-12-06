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
import app.tandemforactual.ui.design.theme.TandemShapes
import app.tandemforactual.ui.design.theme.TandemSpacing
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
    content: @Composable RowScope.() -> Unit,
) {
    val palette = tandemPalette
    val shape = RoundedCornerShape(TandemShapes.medium)
    val resolvedMinHeight = minHeight ?: if (large) 82.dp else 52.dp
    Column(verticalArrangement = Arrangement.spacedBy(TandemSpacing.small)) {
        FieldLabel(label)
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
                    ).padding(
                        start = if (large) TandemSpacing.screen else TandemSpacing.large,
                        end =
                            when {
                                large -> TandemSpacing.screen
                                compactEnd -> TandemSpacing.small
                                else -> TandemSpacing.large
                            },
                        top =
                            when {
                                large -> TandemSpacing.screen
                                compactEnd -> TandemSpacing.xxSmall
                                else -> TandemSpacing.medium
                            },
                        bottom =
                            when {
                                large -> TandemSpacing.screen
                                compactEnd -> TandemSpacing.xxSmall
                                else -> TandemSpacing.medium
                            },
                    ),
            verticalAlignment = verticalAlignment,
            horizontalArrangement = horizontalArrangement,
        ) {
            content()
        }
    }
}
