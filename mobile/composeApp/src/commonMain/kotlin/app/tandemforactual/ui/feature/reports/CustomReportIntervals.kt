@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.reports

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.LocalTextStyle
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import app.tandemforactual.data.planning.CustomReport
import app.tandemforactual.data.planning.CustomReportResult
import app.tandemforactual.data.planning.ReportGrouping
import app.tandemforactual.data.planning.ReportInterval
import app.tandemforactual.data.planning.ReportRow
import app.tandemforactual.ui.core.MAX_REPORT_CHART_ROWS
import app.tandemforactual.ui.core.MAX_REPORT_TABLE_ROWS
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.asUiText
import app.tandemforactual.ui.core.format.resolve
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.format.yearOf
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.formatLiveDate
import app.tandemforactual.ui.core.state.maskedCurrency
import app.tandemforactual.ui.design.charts.AreaChart
import app.tandemforactual.ui.design.charts.SparkBars
import app.tandemforactual.ui.design.charts.sparkBarRange
import app.tandemforactual.ui.design.money.tabularTextStyle
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.design.rows.SectionCardBody
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.home_total
import app.tandemforactual.ui.generated.resources.reports_custom_more_in_table
import app.tandemforactual.ui.generated.resources.reports_custom_showing_top
import app.tandemforactual.ui.generated.resources.reports_highest_month
import app.tandemforactual.ui.generated.resources.reports_interval_daily
import app.tandemforactual.ui.generated.resources.reports_interval_monthly
import app.tandemforactual.ui.generated.resources.reports_interval_none
import app.tandemforactual.ui.generated.resources.reports_interval_quarterly
import app.tandemforactual.ui.generated.resources.reports_interval_weekly
import app.tandemforactual.ui.generated.resources.reports_interval_yearly
import app.tandemforactual.ui.generated.resources.reports_largest_first
import app.tandemforactual.ui.generated.resources.reports_quarter_short
import app.tandemforactual.ui.generated.resources.reports_table
import app.tandemforactual.ui.generated.resources.reports_trend
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

internal val ReportInterval.label: StringResource
    get() =
        when (this) {
            ReportInterval.NONE -> Res.string.reports_interval_none
            ReportInterval.DAILY -> Res.string.reports_interval_daily
            ReportInterval.WEEKLY -> Res.string.reports_interval_weekly
            ReportInterval.MONTHLY -> Res.string.reports_interval_monthly
            ReportInterval.QUARTERLY -> Res.string.reports_interval_quarterly
            ReportInterval.YEARLY -> Res.string.reports_interval_yearly
        }

/** A column or axis name for one interval key: a day (a week by its first day), Nov ’26, Q2 ’26 or 2026. */
internal fun reportIntervalLabel(
    interval: ReportInterval,
    key: String,
): UiText =
    when (interval) {
        ReportInterval.DAILY, ReportInterval.WEEKLY -> {
            formatLiveDate(key).asUiText()
        }

        ReportInterval.NONE, ReportInterval.MONTHLY -> {
            reportMonthAxisLabel(key, withYear = true)
        }

        ReportInterval.QUARTERLY -> {
            val quarter = (key.drop(5).toIntOrNull() ?: 1).let { (it - 1) / 3 + 1 }
            uiText(Res.string.reports_quarter_short, quarter, yearOf(key).takeLast(2))
        }

        else -> {
            key.asUiText()
        }
    }

/** A row's name as shown: an interval row reads as its interval, any other as [ReportNames.row] names it. */
@Composable
internal fun ReportNames.shown(
    report: CustomReport,
    row: ReportRow,
): String =
    if (report.grouping == ReportGrouping.INTERVAL) {
        reportIntervalLabel(report.interval, row.key.orEmpty()).resolve()
    } else {
        row(report.grouping, row)
    }

@Composable
private fun CustomReportResult.intervalLabels(interval: ReportInterval): List<String> =
    intervals.map { reportIntervalLabel(interval, it).resolve() }

/** The totals over time as a line with its first and last point, scrubbable to read any of them. */
@Composable
internal fun CustomReportTrend(
    state: AppState,
    report: CustomReport,
    points: List<Pair<String, Long>>,
    from: String,
    description: StringResource,
) {
    val palette = tandemPalette
    var scrub by remember(points) { mutableStateOf<Int?>(null) }
    val values = points.map { it.second }
    val shown = scrub ?: values.indices.maxBy { values[it] }
    Column(verticalArrangement = Arrangement.spacedBy(TandemSpacing.small)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (scrub == null) stringResource(Res.string.reports_highest_month, points[shown].first) else points[shown].first,
                Modifier.weight(1f),
                color = palette.muted,
                fontSize = TandemTypography.caption,
            )
            Text(
                state.maskedCurrency(values[shown]),
                color = if (values[shown] < 0) palette.negative else palette.text,
                fontSize = TandemTypography.compactBody,
                fontWeight = FontWeight.SemiBold,
                style = tabularTextStyle,
            )
        }
        AreaChart(
            values,
            stringResource(description, stringResource(report.balanceType.label), formatLiveDate(from)),
            height = 140.dp,
            selected = scrub,
            accessibilityInitialSelection = shown,
            accessibilityPointDescription = { index -> "${points[index].first}, ${state.maskedCurrency(values[index])}" },
            onScrub = { scrub = it },
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(points.first().first, Modifier.weight(1f), color = palette.muted, fontSize = TandemTypography.caption)
            Text(points.last().first, color = palette.muted, fontSize = TandemTypography.caption)
        }
    }
}

/** Each group's total in every interval as a row of bars on one scale; touching a bar reads that interval for every group. */
@Composable
internal fun CustomReportIntervalTrend(
    state: AppState,
    report: CustomReport,
    result: CustomReportResult,
    names: ReportNames,
    noun: String,
) {
    val palette = tandemPalette
    val labels = result.intervalLabels(report.interval)
    val top = result.rows.take(MAX_REPORT_CHART_ROWS)
    val range = remember(result) { sparkBarRange(top.flatMap { it.intervals }) }
    var scrub by remember(result) { mutableStateOf<Int?>(null) }
    SectionCard(stringResource(Res.string.reports_trend), stringResource(Res.string.reports_largest_first, noun)) {
        SectionCardBody {
            top.forEach { row ->
                val name = names.shown(report, row)
                Column(verticalArrangement = Arrangement.spacedBy(TandemSpacing.extraSmall)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            name,
                            Modifier.weight(1f).padding(end = TandemSpacing.small),
                            color = palette.text,
                            fontSize = TandemTypography.compactBody,
                        )
                        val amount = scrub?.let { row.intervals[it] } ?: row.totalMinor
                        Text(
                            state.maskedCurrency(amount),
                            color = if (amount < 0) palette.negative else palette.text,
                            fontSize = TandemTypography.compactBody,
                            fontWeight = if (scrub == null) FontWeight.Normal else FontWeight.SemiBold,
                            style = tabularTextStyle,
                        )
                    }
                    SparkBars(
                        row.intervals,
                        range,
                        "$name, " + row.intervals.indices.joinToString { "${labels[it]} ${state.maskedCurrency(row.intervals[it])}" },
                        selected = scrub,
                        onScrub = { scrub = it },
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    scrub?.let { labels[it] } ?: labels.first(),
                    Modifier.weight(1f),
                    color = if (scrub == null) palette.muted else palette.text,
                    fontSize = TandemTypography.caption,
                    fontWeight = if (scrub == null) FontWeight.Normal else FontWeight.SemiBold,
                )
                if (scrub == null) Text(labels.last(), color = palette.muted, fontSize = TandemTypography.caption)
            }
            if (result.rows.size > top.size) {
                Text(
                    stringResource(Res.string.reports_custom_more_in_table, result.rows.size - top.size),
                    color = palette.muted,
                    fontSize = TandemTypography.caption,
                )
            }
        }
    }
}

/** Groups down the side and intervals across, with each group's total at the end of its row and each interval's at the foot. */
@Composable
internal fun CustomReportIntervalTable(
    state: AppState,
    report: CustomReport,
    result: CustomReportResult,
    names: ReportNames,
) {
    val palette = tandemPalette
    val scroll = rememberScrollState()
    val total = stringResource(Res.string.home_total)
    val shown = result.rows.take(MAX_REPORT_TABLE_ROWS)
    SectionCard(stringResource(Res.string.reports_table), null) {
        Column(Modifier.fillMaxWidth()) {
            IntervalTableRow(stringResource(report.grouping.label), result.intervalLabels(report.interval), total, scroll, header = true)
            shown.forEach { row ->
                DividerLine()
                IntervalTableRow(
                    names.shown(report, row),
                    row.intervals.map(state::maskedCurrency),
                    state.maskedCurrency(row.totalMinor),
                    scroll,
                    zeros = row.intervals.map { it == 0L },
                )
            }
            DividerLine()
            IntervalTableRow(
                total,
                result.intervalTotals.map(state::maskedCurrency),
                state.maskedCurrency(result.totalMinor),
                scroll,
                header = true,
            )
            if (result.rows.size > shown.size) {
                Text(
                    stringResource(Res.string.reports_custom_showing_top, shown.size, result.rows.size),
                    Modifier.padding(TandemSpacing.large),
                    color = palette.muted,
                    fontSize = TandemTypography.caption,
                )
            }
        }
    }
}

@Composable
private fun IntervalTableRow(
    name: String,
    cells: List<String>,
    total: String,
    scroll: ScrollState,
    header: Boolean = false,
    zeros: List<Boolean> = emptyList(),
) {
    val palette = tandemPalette
    val color = if (header) palette.muted else palette.text
    val size = if (header) TandemTypography.caption else TandemTypography.compactBody
    val weight = if (header) FontWeight.SemiBold else FontWeight.Normal
    Row(
        Modifier.fillMaxWidth().padding(vertical = TandemSpacing.small),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            name,
            Modifier.width(NAME_COLUMN_WIDTH).padding(start = TandemSpacing.large, end = TandemSpacing.small),
            color = color,
            fontSize = size,
            fontWeight = weight,
        )
        Row(
            Modifier.weight(1f).horizontalScroll(scroll).padding(end = TandemSpacing.large),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(TandemSpacing.small),
        ) {
            cells.forEachIndexed { index, cell ->
                val zero = zeros.getOrElse(index) { false }
                IntervalCell(cell, if (zero) palette.muted else color, size, weight, amount = !header)
            }
            IntervalCell(total, if (header) palette.muted else palette.text, size, FontWeight.SemiBold, amount = !header)
        }
    }
}

@Composable
private fun IntervalCell(
    text: String,
    color: Color,
    size: TextUnit,
    weight: FontWeight,
    amount: Boolean,
) {
    Text(
        text,
        Modifier.width(CELL_WIDTH),
        color = color,
        fontSize = size,
        fontWeight = weight,
        textAlign = TextAlign.End,
        style = if (amount) tabularTextStyle else LocalTextStyle.current,
    )
}

private val NAME_COLUMN_WIDTH = 132.dp

private val CELL_WIDTH = 88.dp
