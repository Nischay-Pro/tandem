package app.tandemforactual.ui.design.charts

import androidx.compose.ui.graphics.Color

/** One series on a [LinesChart]: a value per point, null where it has none, in [color], dashed when [dashed]. */
internal class ChartLine(
    val label: String,
    val values: List<Long?>,
    val color: Color,
    val dashed: Boolean,
)
