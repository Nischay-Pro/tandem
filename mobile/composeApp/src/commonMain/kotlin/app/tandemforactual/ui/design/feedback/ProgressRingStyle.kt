package app.tandemforactual.ui.design.feedback

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp

/**
 * How a [ProgressRing] draws: its unfilled [track], line [stroke], and how long a sweep takes. With [revealFromZero] it sweeps in
 * from empty each time it's shown; otherwise it starts at its value and only animates when the value changes.
 */
internal class ProgressRingStyle(
    val track: Color,
    val stroke: Dp,
    val sweepMillis: Int,
    val revealFromZero: Boolean,
)
