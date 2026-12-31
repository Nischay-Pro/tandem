@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.reports

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import app.tandemforactual.data.planning.CustomReport
import app.tandemforactual.data.planning.CustomReportResult
import app.tandemforactual.data.planning.ReportBalance
import app.tandemforactual.data.planning.ReportGraph
import app.tandemforactual.data.planning.ReportGrouping
import app.tandemforactual.data.planning.ReportMode
import app.tandemforactual.data.planning.ReportRow
import app.tandemforactual.data.planning.ReportSpecialRow
import app.tandemforactual.data.planning.labelsOffered
import app.tandemforactual.data.planning.legendOffered
import app.tandemforactual.ui.core.FULL_TURN_DEGREES
import app.tandemforactual.ui.core.RING_START_DEGREES
import app.tandemforactual.ui.core.format.formatCurrency
import app.tandemforactual.ui.core.format.resolve
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.ReportSettings
import app.tandemforactual.ui.core.state.maskAmount
import app.tandemforactual.ui.design.theme.TandemPalette
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette

/**
 * One series a custom report graph draws: a row's [name] and [color], its [figure] as the table shows it, and its
 * [values] in each interval as the graph plots them, payments upward as Actual draws them. [drill] is the record whose
 * transactions it opens.
 */
internal data class ReportSeries(
    val name: String,
    val color: Color,
    val figure: Long,
    val plotted: Long,
    val values: List<Long>,
    val drill: ReportDrill? = null,
    val named: Boolean = true,
)

/**
 * The row a graph's series stands for, so its transactions can be opened: a [key] read by [grouping], one of Actual's
 * own rows as its [special] kind with no key, and by tag the [tags] of its set.
 */
internal data class ReportDrill(
    val grouping: ReportGrouping,
    val key: String?,
    val special: ReportSpecialRow? = null,
    val tags: List<String> = emptyList(),
)

/** What a series of [grouping] opens. */
internal fun reportDrill(
    grouping: ReportGrouping,
    row: ReportRow,
): ReportDrill = ReportDrill(grouping, row.key, row.special, row.tags)

/**
 * A line of a custom report's table: a row's name and figures, or a group's heading over its categories, as Actual's
 * table lists a report by category.
 */
internal data class ReportTableLine(
    val name: String,
    val row: ReportRow,
    val heading: Boolean,
    val named: Boolean,
)

/** One ring of a donut: its slices' series, drawn between [inner] and [outer] as shares of the ring's radius. */
internal data class DonutRing(
    val slices: List<ReportSeries>,
    val inner: Float,
    val outer: Float,
) {
    val total: Long = slices.sumOf { it.plotted.coerceAtLeast(0L) }

    /** Each slice's start and sweep in degrees, clockwise from the top. */
    fun sweeps(): List<Pair<Float, Float>> {
        var start = RING_START_DEGREES
        return slices.map { slice ->
            val sweep = if (total <= 0L) 0f else slice.plotted.coerceAtLeast(0L).toFloat() / total * FULL_TURN_DEGREES
            (start to sweep).also { start += sweep }
        }
    }
}

/** Actual's custom report view switches, each kept per budget on this device as Actual's local preferences are. */
internal enum class ReportView { LEGEND, LABELS }

internal fun ReportSettings.reportView(
    budgetId: String,
    view: ReportView,
): Boolean = "$budgetId:${view.name}" in reportsViews.split(' ')

internal fun ReportSettings.setReportView(
    budgetId: String,
    view: ReportView,
    on: Boolean,
) {
    val entry = "$budgetId:${view.name}"
    val others = reportsViews.split(' ').filter { it.isNotEmpty() && it != entry }
    reportsViews = (if (on) others + entry else others).joinToString(" ")
}

internal fun AppState.reportView(view: ReportView): Boolean = reportView(selectedBudgetId, view)

internal fun AppState.setReportView(
    view: ReportView,
    on: Boolean,
) = setReportView(selectedBudgetId, view, on)

/** A figure as Actual writes it on a graph: whole units, hidden in privacy mode. */
internal fun AppState.graphLabel(minorUnits: Long): String =
    maskAmount(formatCurrency(minorUnits, budgetDisplaySettings?.copy(hideFraction = true)))

/** A figure as Actual's graphs plot it: payment and net payment figures are negative, so they're turned up. */
internal fun ReportBalance.plotted(figure: Long): Long =
    if (this == ReportBalance.PAYMENT || this == ReportBalance.NET_PAYMENT) -figure else figure

/**
 * Actual's legend colours: a donut and a report by group colour each row in turn, and a report by interval colours its
 * bars by what the balance type shows, money out red and money in green.
 */
internal fun reportSeriesColor(
    report: CustomReport,
    index: Int,
    figure: Long,
    palette: TandemPalette,
): Color {
    val byIndex = palette.categories[index.mod(palette.categories.size)]
    if (report.graph == ReportGraph.DONUT || report.grouping != ReportGrouping.INTERVAL) return byIndex
    return when (report.balanceType) {
        ReportBalance.PAYMENT, ReportBalance.NET_PAYMENT -> palette.negative
        ReportBalance.NET, ReportBalance.BUDGETED -> if (figure < 0) palette.negative else palette.positive
        ReportBalance.DEPOSIT, ReportBalance.NET_DEPOSIT -> palette.positive
    }
}

/** The series [report]'s graph draws from [result]: each interval by interval, else each row across the intervals. */
@Composable
internal fun reportSeries(
    report: CustomReport,
    result: CustomReportResult,
    names: ReportNames,
): List<ReportSeries> {
    val palette = tandemPalette
    val balance = report.balanceType
    return result.rows.mapIndexed { index, row ->
        ReportSeries(
            names.shown(report, row),
            reportSeriesColor(report, index, row.totalMinor, palette),
            row.totalMinor,
            balance.plotted(row.totalMinor),
            row.intervals.map(balance::plotted),
            reportDrill(report.grouping, row),
            names.isName(report.grouping, row),
        )
    }
}

/** Shows [result] as [report]'s graph, with Actual's legend under it when [legend] is on and the graph has one. */
@Composable
internal fun CustomReportGraph(
    state: AppState,
    navigation: AppNavigation,
    report: CustomReport,
    result: CustomReportResult,
    names: ReportNames,
) {
    val series = reportSeries(report, result, names)
    val labels = state.reportView(ReportView.LABELS) && report.labelsOffered
    val legend = state.reportView(ReportView.LEGEND) && report.legendOffered
    val intervalNames = result.intervals.map { reportIntervalLabel(report.interval, it).resolve() }
    when (report.graph) {
        ReportGraph.TABLE -> {
            if (report.mode == ReportMode.TOTAL) {
                ReportTable(state, report, result, names)
            } else {
                CustomReportIntervalTable(state, report, result, names)
            }
        }

        ReportGraph.BAR -> {
            ReportBarGraph(state, series, labels)
        }

        ReportGraph.AREA -> {
            ReportAreaGraph(state, report, result, intervalNames, labels)
        }

        ReportGraph.DONUT -> {
            ReportDonutGraph(state, navigation, report, result, names, labels)
        }

        ReportGraph.STACKED_BAR -> {
            ReportStackedBarGraph(state, series, intervalNames, labels)
        }

        ReportGraph.LINE -> {
            ReportLineGraph(state, report, series, intervalNames, legend)
        }
    }
    if (legend && report.graph != ReportGraph.LINE) ReportLegend(series)
}

/** Actual's legend: each series' colour and name, flowing onto as many lines as they need. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ReportLegend(series: List<ReportSeries>) {
    val palette = tandemPalette
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(TandemSpacing.large),
        verticalArrangement = Arrangement.spacedBy(TandemSpacing.extraSmall),
    ) {
        series.forEach { item ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(TandemSpacing.extraSmall)) {
                Box(Modifier.size(LEGEND_SWATCH).background(item.color, CircleShape))
                Text(item.shownName(), color = palette.muted, fontSize = TandemTypography.caption)
            }
        }
    }
}

private val LEGEND_SWATCH = 10.dp
