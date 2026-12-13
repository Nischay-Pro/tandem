@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.reports

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.tandemforactual.data.planning.CustomReport
import app.tandemforactual.data.planning.CustomReportResult
import app.tandemforactual.data.planning.ReportFlow
import app.tandemforactual.data.planning.ReportRow
import app.tandemforactual.ui.core.MAX_REPORT_TABLE_ROWS
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.RecordNames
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
import app.tandemforactual.ui.generated.resources.reports_custom_showing_top
import app.tandemforactual.ui.generated.resources.reports_share
import app.tandemforactual.ui.generated.resources.reports_table
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun ReportTable(
    state: AppState,
    report: CustomReport,
    result: CustomReportResult,
    names: RecordNames,
) {
    val palette = tandemPalette
    val shares = if (report.flow == ReportFlow.NET) null else customReportShareColumn(result.rows.map(ReportRow::totalMinor))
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
            result.rows.take(MAX_REPORT_TABLE_ROWS).forEachIndexed { index, row ->
                DividerLine()
                TableRow(
                    names.group(report.grouping, row.key),
                    row.count.toString(),
                    shares?.rows?.get(index),
                    state.maskedCurrency(row.totalMinor),
                )
            }
            DividerLine()
            TableRow(
                stringResource(Res.string.home_total),
                result.count.toString(),
                shares?.total,
                state.maskedCurrency(result.totalMinor),
                header = true,
            )
            if (result.rows.size > MAX_REPORT_TABLE_ROWS) {
                Text(
                    stringResource(Res.string.reports_custom_showing_top, MAX_REPORT_TABLE_ROWS, result.rows.size),
                    Modifier.padding(TandemSpacing.large),
                    color = palette.muted,
                    fontSize = TandemTypography.caption,
                )
            }
        }
    }
}

@Composable
private fun TableRow(
    name: String,
    count: String,
    share: String?,
    total: String,
    header: Boolean = false,
) {
    val palette = tandemPalette
    val color = if (header) palette.muted else palette.text
    val size = if (header) TandemTypography.caption else TandemTypography.compactBody
    val weight = if (header) FontWeight.SemiBold else FontWeight.Normal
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
