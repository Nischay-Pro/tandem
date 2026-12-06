@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.design.templates

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp

/** Equal-width items on one line, or in half as many columns, or one, once a word of a label no longer fits its share. */
@Composable
internal fun EqualColumns(
    spacing: Dp,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Layout(content, modifier) { measurables, constraints ->
        val gap = spacing.roundToPx()
        val width = constraints.maxWidth
        val widest = measurables.maxOfOrNull { it.minIntrinsicWidth(constraints.maxHeight) } ?: 0
        val count = measurables.size.coerceAtLeast(1)
        val columns =
            listOf(count, (count + 1) / 2, 1).first { columns ->
                columns == 1 || (width - gap * (columns - 1)) / columns >= widest
            }
        val rows =
            measurables.chunked(columns).map { row ->
                val cell = (width - gap * (row.size - 1)) / row.size
                val height = row.maxOf { it.maxIntrinsicHeight(cell) }
                row.map { it.measure(Constraints(cell, cell, height, height)) }
            }
        val totalHeight = rows.sumOf { row -> row.maxOf { it.height } } + gap * (rows.size - 1).coerceAtLeast(0)
        layout(width, totalHeight) {
            var y = 0
            rows.forEach { row ->
                var x = 0
                row.forEach { placeable ->
                    placeable.place(x, y)
                    x += placeable.width + gap
                }
                y += row.maxOf { it.height } + gap
            }
        }
    }
}
