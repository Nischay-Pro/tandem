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
import app.tandemforactual.ui.core.MAX_REPORT_TABLE_ROWS
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.asUiText
import app.tandemforactual.ui.core.format.resolve
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.format.yearOf
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.formatLiveDate
import app.tandemforactual.ui.core.state.maskedCurrency
import app.tandemforactual.ui.design.money.tabularTextStyle
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.home_total
import app.tandemforactual.ui.generated.resources.reports_custom_showing_top
import app.tandemforactual.ui.generated.resources.reports_interval_daily
import app.tandemforactual.ui.generated.resources.reports_interval_monthly
import app.tandemforactual.ui.generated.resources.reports_interval_quarterly
import app.tandemforactual.ui.generated.resources.reports_interval_weekly
import app.tandemforactual.ui.generated.resources.reports_interval_yearly
import app.tandemforactual.ui.generated.resources.reports_quarter_short
import app.tandemforactual.ui.generated.resources.reports_table
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

internal val ReportInterval.label: StringResource
    get() =
        when (this) {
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

        ReportInterval.MONTHLY -> {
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
    val lines = reportTableLines(report, result, names)
    val shown = lines.take(MAX_REPORT_TABLE_ROWS)
    SectionCard(stringResource(Res.string.reports_table), null) {
        Column(Modifier.fillMaxWidth()) {
            IntervalTableRow(stringResource(report.grouping.label), result.intervalLabels(report.interval), total, scroll, header = true)
            shown.forEach { line ->
                DividerLine()
                IntervalTableRow(
                    line.name,
                    line.row.intervals.map(state::maskedCurrency),
                    state.maskedCurrency(line.row.totalMinor),
                    scroll,
                    zeros = line.row.intervals.map { it == 0L },
                    heading = line.heading,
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
            if (lines.size > shown.size) {
                Text(
                    stringResource(Res.string.reports_custom_showing_top, shown.size, lines.size),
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
    heading: Boolean = false,
) {
    val palette = tandemPalette
    val color = if (header) palette.muted else palette.text
    val size = if (header) TandemTypography.caption else TandemTypography.compactBody
    val weight = if (header || heading) FontWeight.SemiBold else FontWeight.Normal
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
