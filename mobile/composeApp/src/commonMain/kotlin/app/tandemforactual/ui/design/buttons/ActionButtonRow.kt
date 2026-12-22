@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.design.buttons

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.unit.Constraints
import app.tandemforactual.ui.design.theme.TandemSpacing

/**
 * Buttons that belong together: side by side at equal widths and heights while each label fits on one line, and otherwise
 * one above the other at full width, so a long translation or large text never squeezes a label. While one is busy the
 * buttons stay where they are, since its label and spinner are only passing.
 */
@Composable
internal fun ActionButtonRow(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val shape = remember { ButtonRowShape() }
    Layout(content, modifier.fillMaxWidth()) { measurables, constraints ->
        val gap = TandemSpacing.small.roundToPx()
        val width = constraints.maxWidth
        val gaps = gap * (measurables.size - 1).coerceAtLeast(0)
        val share = (width - gaps) / measurables.size.coerceAtLeast(1)
        val beside = shape.beside(measurables, width, share)
        val buttonWidth = if (beside) share else width
        val lowest = if (beside) measurables.maxOfOrNull { it.minIntrinsicHeight(share) } ?: 0 else 0
        val buttons = measurables.map { it.measure(Constraints(buttonWidth, buttonWidth, minHeight = lowest)) }
        val height = if (beside) buttons.maxOfOrNull { it.height } ?: 0 else buttons.sumOf { it.height } + gaps
        layout(width, height) {
            var along = 0
            buttons.forEach { button ->
                if (beside) {
                    button.placeRelative(along, 0)
                    along += button.width + gap
                } else {
                    button.placeRelative(0, along)
                    along += button.height + gap
                }
            }
        }
    }
}

/** Marks a button as busy for the [ActionButtonRow] it is in. */
internal fun Modifier.busyInRow(busy: Boolean): Modifier = if (busy) layoutId(BusyButton) else this

private object BusyButton

private class ButtonRowShape {
    private var width = -1
    private var beside = true

    fun beside(
        buttons: List<Measurable>,
        rowWidth: Int,
        share: Int,
    ): Boolean {
        if (rowWidth != width || buttons.none { it.layoutId == BusyButton }) {
            width = rowWidth
            beside = buttons.all { it.maxIntrinsicWidth(Constraints.Infinity) <= share }
        }
        return beside
    }
}
