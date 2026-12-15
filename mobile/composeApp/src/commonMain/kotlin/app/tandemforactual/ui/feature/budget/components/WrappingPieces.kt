@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.budget.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.layout.IntrinsicMeasurable
import androidx.compose.ui.layout.IntrinsicMeasureScope
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasurePolicy
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset

/**
 * Pieces on one line, each moving to the next line when it doesn't fit. Its narrowest width is its widest piece, so a
 * list row keeps its trailing amount beside the pieces and wraps them instead.
 */
@Composable
internal fun WrappingPieces(
    gap: Dp,
    content: @Composable () -> Unit,
) {
    Layout(content, measurePolicy = remember(gap) { WrappingPiecesPolicy(gap) })
}

private class WrappingPiecesPolicy(
    private val gap: Dp,
) : MeasurePolicy {
    override fun MeasureScope.measure(
        measurables: List<Measurable>,
        constraints: Constraints,
    ): MeasureResult {
        val maxWidth = constraints.maxWidth
        val gapPx = gap.roundToPx()
        val pieces = measurables.map { it.measure(Constraints(maxWidth = maxWidth, maxHeight = constraints.maxHeight)) }
        val positions = ArrayList<IntOffset>(pieces.size)
        var x = 0
        var y = 0
        var lineHeight = 0
        var width = 0
        pieces.forEach { piece ->
            if (x > 0 && x + gapPx + piece.width > maxWidth) {
                y += lineHeight
                x = 0
                lineHeight = 0
            }
            val start = if (x == 0) 0 else x + gapPx
            positions += IntOffset(start, y)
            x = start + piece.width
            lineHeight = maxOf(lineHeight, piece.height)
            width = maxOf(width, x)
        }
        val height = (y + lineHeight).coerceIn(constraints.minHeight, constraints.maxHeight)
        return layout(width.coerceIn(constraints.minWidth, maxWidth), height) {
            pieces.forEachIndexed { index, piece -> piece.place(positions[index]) }
        }
    }

    override fun IntrinsicMeasureScope.minIntrinsicWidth(
        measurables: List<IntrinsicMeasurable>,
        height: Int,
    ): Int = measurables.maxOfOrNull { it.maxIntrinsicWidth(height) } ?: 0

    override fun IntrinsicMeasureScope.maxIntrinsicWidth(
        measurables: List<IntrinsicMeasurable>,
        height: Int,
    ): Int = measurables.sumOf { it.maxIntrinsicWidth(height) } + gap.roundToPx() * (measurables.size - 1).coerceAtLeast(0)
}
