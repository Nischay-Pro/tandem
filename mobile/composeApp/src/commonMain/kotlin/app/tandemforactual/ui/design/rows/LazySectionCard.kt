@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.design.rows

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.design.theme.TandemShapes
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTextStyles
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette

/**
 * A [SectionCard] spread over lazy list items, so a long list of rows is composed only as it scrolls into view. Rows
 * sit straight in the card with a divider between them, and [footer] closes the card under the last row.
 */
internal fun <T> LazyListScope.lazySectionCard(
    keyPrefix: String,
    title: String,
    detail: String?,
    rows: List<T>,
    rowKey: (T) -> Any,
    footer: (@Composable () -> Unit)? = null,
    row: @Composable (T) -> Unit,
) {
    item(key = "$keyPrefix:top") {
        CardSlice(roundTop = true, roundBottom = rows.isEmpty() && footer == null) {
            LazySectionCardTitle(title, detail)
        }
    }
    itemsIndexed(rows, key = { _, item -> "$keyPrefix:row:${rowKey(item)}" }) { index, item ->
        CardSlice(roundTop = false, roundBottom = footer == null && index == rows.lastIndex) {
            DividerLine()
            row(item)
        }
    }
    if (footer != null) {
        item(key = "$keyPrefix:footer") {
            CardSlice(roundTop = false, roundBottom = true) {
                DividerLine()
                footer()
            }
        }
    }
}

@Composable
private fun LazySectionCardTitle(
    title: String,
    detail: String?,
) {
    val palette = tandemPalette
    Column(
        Modifier.fillMaxWidth().padding(horizontal = TandemSpacing.large, vertical = TandemSpacing.medium),
        verticalArrangement = Arrangement.spacedBy(TandemSpacing.extraSmall),
    ) {
        Text(title, modifier = Modifier.semantics { heading() }, color = palette.text, style = TandemTextStyles.title)
        detail?.let { Text(it, color = palette.muted, fontSize = TandemTypography.caption) }
    }
}

/** One piece of the card: its sides, plus the rounded top or bottom edge when it starts or ends the card. */
@Composable
private fun CardSlice(
    roundTop: Boolean,
    roundBottom: Boolean,
    content: @Composable ColumnScope.() -> Unit,
) {
    val palette = tandemPalette
    Column(
        Modifier
            .padding(horizontal = TandemSpacing.large)
            .fillMaxWidth()
            .clip(sliceShape(roundTop, roundBottom))
            .background(palette.surface)
            .drawWithContent {
                drawContent()
                drawSliceBorder(palette.border, roundTop, roundBottom)
            },
    ) {
        CompositionLocalProvider(LocalRowsFillCard provides true) { content() }
    }
}

private fun sliceShape(
    roundTop: Boolean,
    roundBottom: Boolean,
): Shape {
    val top = if (roundTop) TandemShapes.large else 0.dp
    val bottom = if (roundBottom) TandemShapes.large else 0.dp
    return if (roundTop || roundBottom) RoundedCornerShape(top, top, bottom, bottom) else RectangleShape
}

/** Draws the card's rounded outline, stretched past the slice's open edges, which the slice's clip cuts off. */
private fun DrawScope.drawSliceBorder(
    color: Color,
    roundTop: Boolean,
    roundBottom: Boolean,
) {
    val stroke = 1.dp.toPx()
    val radius = TandemShapes.large.toPx()
    val overhang = radius * 2
    val top = if (roundTop) stroke / 2 else -overhang
    val bottom = if (roundBottom) size.height - stroke / 2 else size.height + overhang
    drawRoundRect(
        color = color,
        topLeft = Offset(stroke / 2, top),
        size = Size(size.width - stroke, bottom - top),
        cornerRadius = CornerRadius(radius),
        style = Stroke(stroke),
    )
}
