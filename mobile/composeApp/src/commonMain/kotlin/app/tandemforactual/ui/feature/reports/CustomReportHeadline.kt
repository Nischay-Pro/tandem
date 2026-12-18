@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.reports

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.font.FontWeight
import app.tandemforactual.data.planning.CustomReport
import app.tandemforactual.data.planning.CustomReportResult
import app.tandemforactual.data.planning.ReportGrouping
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.formatLiveDate
import app.tandemforactual.ui.core.state.maskedCurrency
import app.tandemforactual.ui.design.money.tabularTextStyle
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemAlloFamily
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.reports_custom_summary
import app.tandemforactual.ui.generated.resources.reports_noun_account
import app.tandemforactual.ui.generated.resources.reports_noun_category
import app.tandemforactual.ui.generated.resources.reports_noun_group
import app.tandemforactual.ui.generated.resources.reports_noun_interval
import app.tandemforactual.ui.generated.resources.reports_noun_payee
import app.tandemforactual.ui.generated.resources.reports_noun_tag
import app.tandemforactual.ui.generated.resources.session_dot_pair
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** A report's balance type and dates, its total, and how many transactions and rows make it up. */
@Composable
internal fun ReportHeadline(
    state: AppState,
    report: CustomReport,
    result: CustomReportResult,
) {
    val palette = tandemPalette
    Column(verticalArrangement = Arrangement.spacedBy(TandemSpacing.extraSmall)) {
        Text(
            stringResource(
                Res.string.session_dot_pair,
                stringResource(report.balanceType.label),
                "${formatLiveDate(result.from)} – ${formatLiveDate(result.to)}",
            ),
            color = palette.muted,
            fontSize = TandemTypography.body,
        )
        Text(
            state.maskedCurrency(result.totalMinor),
            color = palette.text,
            fontSize = TandemTypography.heroTitle,
            fontWeight = FontWeight.SemiBold,
            fontFamily = tandemAlloFamily(),
            style = tabularTextStyle,
        )
        Text(
            pluralStringResource(
                Res.plurals.reports_custom_summary,
                result.count,
                result.count,
                result.rows.size,
                groupNoun(report.grouping, result.rows.size),
            ),
            color = palette.muted,
            fontSize = TandemTypography.compactBody,
        )
    }
}

/** What a report's rows are, such as "categories", for [count] of them. */
@Composable
internal fun groupNoun(
    grouping: ReportGrouping,
    count: Int = 2,
): String =
    when (grouping) {
        ReportGrouping.CATEGORY, ReportGrouping.CATEGORY_GROUP -> pluralStringResource(Res.plurals.reports_noun_category, count)
        ReportGrouping.GROUP -> pluralStringResource(Res.plurals.reports_noun_group, count)
        ReportGrouping.PAYEE -> pluralStringResource(Res.plurals.reports_noun_payee, count)
        ReportGrouping.ACCOUNT -> pluralStringResource(Res.plurals.reports_noun_account, count)
        ReportGrouping.TAG -> pluralStringResource(Res.plurals.reports_noun_tag, count)
        ReportGrouping.INTERVAL -> pluralStringResource(Res.plurals.reports_noun_interval, count)
    }
