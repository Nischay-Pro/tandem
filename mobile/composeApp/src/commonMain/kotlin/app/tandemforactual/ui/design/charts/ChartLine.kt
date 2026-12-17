package app.tandemforactual.ui.design.charts

import androidx.compose.ui.graphics.Color

/**
 * One series on a [LinesChart]: a value per point, null where it has none, in [color], dashed when [dashed]. [dashes]
 * gives the dash and gap lengths in dp when a dashed line needs its own pattern, and [belowZero] colours the line where
 * it dips under zero.
 */
internal class ChartLine(
    val label: String,
    val values: List<Long?>,
    val color: Color,
    val dashed: Boolean,
    val dashes: List<Float> = emptyList(),
    val belowZero: Color? = null,
)

/**
 * How a [LinesChart] draws: from zero up, or over just the range its values cover, with the legend under it or not, and
 * the colour of its marker line.
 */
internal class LinesChartStyle(
    val zeroBased: Boolean,
    val legend: Boolean,
    val markerColor: Color?,
)
