package app.tandemforactual.ui.design.charts

/** A shaded range around a [BandChart]'s line, from [low] to [high] at each point; [outlined] edges get a thin line each. */
internal class ChartBand(
    val low: List<Long>,
    val high: List<Long>,
    val outlined: Boolean = false,
)
