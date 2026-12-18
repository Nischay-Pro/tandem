package app.tandemforactual.data.planning

/** Actual's custom report modes: totals over the whole period, or each interval over time; [wire] is Actual's own name. */
enum class ReportMode(
    val wire: String,
) {
    TOTAL("total"),
    TIME("time"),
    ;

    /** The graphs Actual offers in this mode, in its toolbar's order. */
    val graphs: List<ReportGraph>
        get() = ReportGraph.entries.filter { graphRule(this, it) != null }
}

/** Actual's custom report graphs, by Actual's own names. */
enum class ReportGraph(
    val wire: String,
) {
    TABLE("TableGraph"),
    BAR("BarGraph"),
    STACKED_BAR("StackedBarGraph"),
    LINE("LineGraph"),
    AREA("AreaGraph"),
    DONUT("DonutGraph"),
}

/**
 * What Actual allows with one graph in one mode: the groupings and balance types it greys out and the ones it moves to
 * instead, the order it sorts in when the graph is chosen, and whether the legend, labels and sort are off.
 */
internal class ReportGraphRule(
    val disabledSplit: Set<ReportGrouping>,
    val defaultSplit: ReportGrouping,
    val disabledType: Set<ReportBalance>,
    val defaultSort: ReportSort,
    val flags: Set<ReportGraphFlag>,
)

/** The things Actual switches off for some graphs. */
internal enum class ReportGraphFlag { NO_LEGEND, NO_LABELS, NO_SORT }

private val EVERY_SPLIT_BUT_INTERVAL = ReportGrouping.entries.toSet() - ReportGrouping.INTERVAL
private val TIME_SPLITS_OFF = setOf(ReportGrouping.INTERVAL, ReportGrouping.CATEGORY_GROUP)
private val DONUT_ONLY = setOf(ReportGrouping.CATEGORY_GROUP)

private fun rule(
    disabledSplit: Set<ReportGrouping>,
    defaultSort: ReportSort = ReportSort.DESCENDING,
    vararg flags: ReportGraphFlag,
    disabledType: Set<ReportBalance> = emptySet(),
) = ReportGraphRule(
    disabledSplit,
    if (ReportGrouping.CATEGORY in disabledSplit) ReportGrouping.INTERVAL else ReportGrouping.CATEGORY,
    disabledType,
    defaultSort,
    flags.toSet(),
)

private val TOTAL_RULES =
    mapOf(
        ReportGraph.TABLE to rule(DONUT_ONLY, ReportSort.BUDGET, ReportGraphFlag.NO_LEGEND, ReportGraphFlag.NO_LABELS),
        ReportGraph.BAR to rule(DONUT_ONLY),
        ReportGraph.AREA to rule(EVERY_SPLIT_BUT_INTERVAL, ReportSort.DESCENDING, ReportGraphFlag.NO_LEGEND, ReportGraphFlag.NO_SORT),
        ReportGraph.DONUT to rule(emptySet(), disabledType = setOf(ReportBalance.NET)),
    )

private val TIME_RULES =
    mapOf(
        ReportGraph.TABLE to
            rule(
                TIME_SPLITS_OFF,
                ReportSort.DESCENDING,
                ReportGraphFlag.NO_LEGEND,
                ReportGraphFlag.NO_LABELS,
                ReportGraphFlag.NO_SORT,
                disabledType = setOf(ReportBalance.NET_PAYMENT, ReportBalance.NET_DEPOSIT),
            ),
        ReportGraph.STACKED_BAR to rule(TIME_SPLITS_OFF, ReportSort.DESCENDING, ReportGraphFlag.NO_SORT),
        ReportGraph.LINE to rule(TIME_SPLITS_OFF, ReportSort.DESCENDING, ReportGraphFlag.NO_LABELS, ReportGraphFlag.NO_SORT),
    )

/** Actual's rule for [graph] in [mode], or null when the mode doesn't offer the graph. */
internal fun graphRule(
    mode: ReportMode,
    graph: ReportGraph,
): ReportGraphRule? = (if (mode == ReportMode.TOTAL) TOTAL_RULES else TIME_RULES)[graph]

/** The rule for this report's graph, or the mode's table when a saved report pairs a graph its mode doesn't offer. */
internal val CustomReport.graphRule: ReportGraphRule
    get() = (if (mode == ReportMode.TOTAL) TOTAL_RULES else TIME_RULES).let { it[graph] ?: it.getValue(ReportGraph.TABLE) }

/** Whether Actual lets this report's graph show a legend. */
val CustomReport.legendOffered: Boolean get() = ReportGraphFlag.NO_LEGEND !in graphRule.flags

/** Whether Actual lets this report's graph show value labels. */
val CustomReport.labelsOffered: Boolean get() = ReportGraphFlag.NO_LABELS !in graphRule.flags

/** Whether Actual shows the sort choice: always for a table, else unless the graph or a by-interval report turns it off. */
val CustomReport.sortOffered: Boolean
    get() = graph == ReportGraph.TABLE || (grouping != ReportGrouping.INTERVAL && ReportGraphFlag.NO_SORT !in graphRule.flags)

/** Whether Actual's trend line option is open: only a line graph draws them. */
val CustomReport.trendLinesOffered: Boolean get() = graph == ReportGraph.LINE

/** Whether Actual offers [grouping] for this report's graph and balance type. */
fun CustomReport.offers(grouping: ReportGrouping): Boolean = grouping !in graphRule.disabledSplit && balanceType.offers(grouping)

/** Whether Actual offers [balance] for this report's graph; a bar graph by interval takes every balance type. */
fun CustomReport.offers(balance: ReportBalance): Boolean =
    (graph == ReportGraph.BAR && grouping == ReportGrouping.INTERVAL) || balance !in graphRule.disabledType

/**
 * This report shown as [graph], as Actual's toolbar switches it: a grouping or balance type the graph greys out moves to
 * the graph's own, and the rows take the graph's default order.
 */
fun CustomReport.withGraph(graph: ReportGraph): CustomReport = copy(graph = graph).withGraphDefaults(graph, sort = true)

/**
 * This report in [mode], as Actual switches it: a bar graph becomes a stacked one over time and back, any other graph the
 * mode lacks becomes a table, and a grouping or balance type the graph greys out moves to its own.
 */
fun CustomReport.withMode(mode: ReportMode): CustomReport {
    val swapped =
        when {
            mode == ReportMode.TIME && graph == ReportGraph.BAR -> ReportGraph.STACKED_BAR
            mode == ReportMode.TOTAL && graph == ReportGraph.STACKED_BAR -> ReportGraph.BAR
            graphRule(mode, graph) == null -> ReportGraph.TABLE
            else -> graph
        }
    return copy(mode = mode, graph = swapped).withGraphDefaults(swapped, sort = false)
}

/**
 * This report split by [grouping]. As Actual does, the rows take the graph's default order, and a balance type the graph
 * greys out moves to its own.
 */
fun CustomReport.withGrouping(grouping: ReportGrouping): CustomReport {
    val rule = graphRule
    val kept = if (this.grouping in rule.disabledSplit) rule.defaultSplit else grouping
    return copy(grouping = kept, sortBy = rule.defaultSort).withGraphDefaults(graph, sort = false)
}

private fun CustomReport.withGraphDefaults(
    graph: ReportGraph,
    sort: Boolean,
): CustomReport {
    val rule = graphRule(mode, graph) ?: return this
    return copy(
        grouping = if (grouping in rule.disabledSplit) rule.defaultSplit else grouping,
        balanceType = if (balanceType in rule.disabledType) ReportBalance.PAYMENT else balanceType,
        sortBy = if (sort) rule.defaultSort else sortBy,
    )
}

/**
 * Actual's trend line for one series: the least-squares line through its values at 0, 1, 2…, from its height at the
 * first interval to its height at the last; none for fewer than two values.
 */
fun reportTrendLine(values: List<Long>): Pair<Double, Double>? {
    val n = values.size
    if (n < 2) return null
    val sumX = n * (n - 1) / 2.0
    val sumSquares = (n - 1) * n * (2.0 * n - 1) / SUM_OF_SQUARES_DIVISOR
    val denominator = n * sumSquares - sumX * sumX
    val sumY = values.sumOf { it.toDouble() }
    val sumXY = values.withIndex().sumOf { (x, y) -> x * y.toDouble() }
    val slope = (n * sumXY - sumX * sumY) / denominator
    val intercept = (sumY - slope * sumX) / n
    return intercept to intercept + slope * (n - 1)
}

private const val SUM_OF_SQUARES_DIVISOR = 6.0
