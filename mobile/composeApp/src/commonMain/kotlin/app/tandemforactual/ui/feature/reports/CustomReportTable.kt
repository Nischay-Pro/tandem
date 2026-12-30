@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.reports

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.tandemforactual.data.planning.CustomReport
import app.tandemforactual.data.planning.CustomReportResult
import app.tandemforactual.data.planning.ReportGrouping
import app.tandemforactual.data.planning.ReportRow
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.maskedCurrency
import app.tandemforactual.ui.design.money.tabularTextStyle
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.home_total
import app.tandemforactual.ui.generated.resources.reports_count
import app.tandemforactual.ui.generated.resources.reports_share
import app.tandemforactual.ui.generated.resources.reports_table
import kotlin.math.abs
import org.jetbrains.compose.resources.stringResource

/**
 * The table's lines for [report]: by category each group heads its categories, as Actual shows them, unless the groups
 * cover other intervals than the report's; any other report lists its rows.
 */
@Composable
internal fun reportTableLines(
    report: CustomReport,
    result: CustomReportResult,
    names: ReportNames,
): List<ReportTableLine> {
    val groups =
        result.groups?.takeIf { report.grouping == ReportGrouping.CATEGORY && it.intervals == result.intervals }
            ?: return result.rows.map { ReportTableLine(names.shown(report, it), it, false, names.isName(report.grouping, it)) }
    return groups.groups.flatMap { group ->
        fun line(
            grouping: ReportGrouping,
            row: ReportRow,
            heading: Boolean,
        ) = ReportTableLine(names.row(grouping, row), row, heading, names.isName(grouping, row))
        listOf(line(ReportGrouping.GROUP, group.row, true)) + group.categories.map { line(ReportGrouping.CATEGORY, it, false) }
    }
}

/** Each line's share among the lines like it, groups among groups and rows among rows, with the rows' total share. */
private fun shares(lines: List<ReportTableLine>): Pair<List<String>, String>? {
    val rows = lines.filterNot { it.heading }
    val ofRows = customReportShareColumn(rows.map { abs(it.row.totalMinor) }) ?: return null
    val ofGroups = customReportShareColumn(lines.filter { it.heading }.map { abs(it.row.totalMinor) })
    var row = 0
    var group = 0
    val each = lines.map { if (it.heading) ofGroups?.rows?.get(group++) ?: "—" else ofRows.rows[row++] }
    return each to ofRows.total
}

@Composable
internal fun ReportTable(
    state: AppState,
    report: CustomReport,
    result: CustomReportResult,
    names: ReportNames,
) {
    val lines = reportTableLines(report, result, names)
    val shares = if (report.balanceType.signed) null else shares(lines)
    SectionCard(stringResource(Res.string.reports_table), null) {
        Column(Modifier.fillMaxWidth()) {
            val shareLabel = stringResource(Res.string.reports_share)
            TableRow(
                stringResource(report.grouping.label),
                stringResource(Res.string.reports_count),
                shares?.let { shareLabel },
                stringResource(Res.string.home_total),
                header = true,
            )
            ReportTableRows(lines) { index, line ->
                TableRow(
                    line.shownName(),
                    line.row.count.toString(),
                    shares?.first?.get(index),
                    state.maskedCurrency(line.row.totalMinor),
                    heading = line.heading,
                )
            }
            DividerLine()
            TableRow(
                stringResource(Res.string.home_total),
                result.count.toString(),
                shares?.second,
                state.maskedCurrency(result.totalMinor),
                header = true,
            )
        }
    }
}

/**
 * Every line of a custom report's table, as Actual lists them all, between the fixed header and total rows. Like
 * Actual's table the lines scroll in their own area, and only those in view are composed, so long reports stay smooth.
 */
@Composable
internal fun ReportTableRows(
    lines: List<ReportTableLine>,
    row: @Composable (Int, ReportTableLine) -> Unit,
) {
    LazyColumn(Modifier.fillMaxWidth().heightIn(max = TABLE_ROWS_MAX_HEIGHT)) {
        itemsIndexed(lines) { index, line ->
            DividerLine()
            row(index, line)
        }
    }
}

private val TABLE_ROWS_MAX_HEIGHT = 480.dp

@Composable
private fun TableRow(
    name: String,
    count: String,
    share: String?,
    total: String,
    header: Boolean = false,
    heading: Boolean = false,
) {
    val palette = tandemPalette
    val color = if (header) palette.muted else palette.text
    val size = if (header) TandemTypography.caption else TandemTypography.compactBody
    val weight = if (header || heading) FontWeight.SemiBold else FontWeight.Normal
    Row(
        Modifier.fillMaxWidth().padding(horizontal = TandemSpacing.large, vertical = TandemSpacing.small),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(TandemSpacing.small),
    ) {
        Text(name, Modifier.weight(1f), color = color, fontSize = size, fontWeight = weight)
        Text(count, Modifier.widthIn(min = 44.dp), color = color, fontSize = size, fontWeight = weight, textAlign = TextAlign.End)
        share?.let {
            Text(
                it,
                Modifier.widthIn(min = 44.dp),
                color = color,
                fontSize = size,
                fontWeight = weight,
                textAlign = TextAlign.End,
            )
        }
        Text(
            total,
            Modifier.widthIn(min = 88.dp),
            color = color,
            fontSize = size,
            fontWeight = weight,
            textAlign = TextAlign.End,
            style = tabularTextStyle,
        )
    }
}
