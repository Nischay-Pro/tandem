@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.design.buttons

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import app.tandemforactual.ui.design.theme.TandemSpacing

/**
 * Buttons that belong together: side by side at equal widths while each label fits on one line, and otherwise one above
 * the other at full width, so a long translation or large text never squeezes a label.
 */
@Composable
internal fun ActionButtonRow(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Layout(content, modifier.fillMaxWidth()) { measurables, constraints ->
        val gap = TandemSpacing.small.roundToPx()
        val width = constraints.maxWidth
        val gaps = gap * (measurables.size - 1).coerceAtLeast(0)
        val share = (width - gaps) / measurables.size.coerceAtLeast(1)
        val beside = measurables.all { it.maxIntrinsicWidth(Constraints.Infinity) <= share }
        val buttonWidth = if (beside) share else width
        val buttons = measurables.map { it.measure(Constraints(minWidth = buttonWidth, maxWidth = buttonWidth)) }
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
