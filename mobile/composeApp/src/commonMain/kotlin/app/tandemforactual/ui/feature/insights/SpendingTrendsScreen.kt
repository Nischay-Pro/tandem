@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.insights
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.font.FontWeight
import app.tandemforactual.data.planning.SpendingInsights
import app.tandemforactual.data.planning.TrendBaseline
import app.tandemforactual.data.planning.TrendDirection
import app.tandemforactual.data.planning.TrendReport
import app.tandemforactual.ui.core.format.platformTodayIsoDate
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.RecordNames
import app.tandemforactual.ui.core.state.incomeCategoryIds
import app.tandemforactual.ui.core.state.maskedCurrency
import app.tandemforactual.ui.core.state.offBudgetAccountIds
import app.tandemforactual.ui.core.state.rememberBudgetTransactions
import app.tandemforactual.ui.core.state.rememberRecordNames
import app.tandemforactual.ui.design.feedback.EmptyStateCard
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.inputs.FilterPills
import app.tandemforactual.ui.design.money.amountAnnotatedString
import app.tandemforactual.ui.design.money.tabularTextStyle
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.design.rows.SkeletonRows
import app.tandemforactual.ui.design.templates.PageColumn
import app.tandemforactual.ui.design.templates.PageColumns
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemAlloFamily
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.insights_by_category
import app.tandemforactual.ui.generated.resources.insights_trends_amount_last_month
import app.tandemforactual.ui.generated.resources.insights_trends_amount_on_average
import app.tandemforactual.ui.generated.resources.insights_trends_average
import app.tandemforactual.ui.generated.resources.insights_trends_in_line
import app.tandemforactual.ui.generated.resources.insights_trends_last_month
import app.tandemforactual.ui.generated.resources.insights_trends_less_than
import app.tandemforactual.ui.generated.resources.insights_trends_more_than
import app.tandemforactual.ui.generated.resources.insights_trends_no_history
import app.tandemforactual.ui.generated.resources.insights_trends_no_history_detail
import app.tandemforactual.ui.generated.resources.insights_trends_no_spending
import app.tandemforactual.ui.generated.resources.insights_trends_no_spending_detail
import app.tandemforactual.ui.generated.resources.insights_trends_note
import app.tandemforactual.ui.generated.resources.insights_trends_partial_month
import app.tandemforactual.ui.generated.resources.insights_trends_spent_in
import app.tandemforactual.ui.generated.resources.insights_trends_up_down
import app.tandemforactual.ui.generated.resources.insights_trends_vs_average
import app.tandemforactual.ui.generated.resources.insights_trends_vs_last_month
import org.jetbrains.compose.resources.stringResource

/** Spending in each category this month against last month or a recent average, biggest moves first. */
@Composable
internal fun SpendingTrendsScreen(
    state: AppState,
    mobileSession: TandemMobileSession,
    onOpenCategoryActivity: (categoryId: String, categoryName: String) -> Unit,
) {
    var baseline by rememberSaveable { mutableStateOf(TrendBaseline.LAST_MONTH) }
    val transactions = rememberBudgetTransactions(state, mobileSession)
    val names = mobileSession.rememberRecordNames()
    val income = remember(mobileSession.categoryRecords, mobileSession.categoryGroupRecords) { mobileSession.incomeCategoryIds() }
    val offBudget = remember(mobileSession.accountRecords) { mobileSession.offBudgetAccountIds() }
    val monthStart = state.monthStart
    val entries =
        remember(transactions, income, offBudget, monthStart) {
            transactions?.let { SpendingInsights.entries(monthStart.inPeriods(it), income, offBudget) }
        }
    val monthId = state.selectedMonthId
    val today = monthStart.periodDate(platformTodayIsoDate())
    val report = remember(entries, monthId, baseline, today) { entries?.let { SpendingInsights.trends(it, monthId, baseline, today) } }
    val comparedWith =
        when (baseline) {
            TrendBaseline.LAST_MONTH -> stringResource(Res.string.insights_trends_vs_last_month)
            else -> stringResource(Res.string.insights_trends_vs_average, report?.baselineMonths ?: baseline.months)
        }
    if (report == null) {
        PageColumn(verticalSpacing = TandemSpacing.large) { SkeletonRows() }
        return
    }
    PageColumns(
        primary = {
            SpendingTrendsHeadline(state, report, comparedWith)
            TrendBaselinePills(baseline) { baseline = it }
            report.throughDay?.let { day ->
                InlineMessage(
                    stringResource(Res.string.insights_trends_partial_month, state.selectedMonth, day),
                    InlineMessageKind.INFO,
                )
            }
        },
        secondary = {
            SpendingTrendsBody(state, report, names, baseline, comparedWith, onOpenCategoryActivity)
            InlineMessage(stringResource(Res.string.insights_trends_note), InlineMessageKind.INFO)
        },
    )
}

@Composable
private fun TrendBaselinePills(
    baseline: TrendBaseline,
    onBaselineChange: (TrendBaseline) -> Unit,
) {
    FilterPills(
        listOf(
            TrendBaseline.LAST_MONTH to stringResource(Res.string.insights_trends_last_month),
            TrendBaseline.AVERAGE_3 to stringResource(Res.string.insights_trends_average, TrendBaseline.AVERAGE_3.months),
            TrendBaseline.AVERAGE_6 to stringResource(Res.string.insights_trends_average, TrendBaseline.AVERAGE_6.months),
        ),
        baseline,
        onBaselineChange,
    )
}

@Composable
private fun SpendingTrendsBody(
    state: AppState,
    report: TrendReport,
    names: RecordNames,
    baseline: TrendBaseline,
    comparedWith: String,
    onOpenCategoryActivity: (categoryId: String, categoryName: String) -> Unit,
) {
    when {
        report.baselineMonths == 0 -> {
            EmptyStateCard(
                stringResource(Res.string.insights_trends_no_history),
                stringResource(Res.string.insights_trends_no_history_detail, state.selectedMonth),
            )
        }

        report.categories.isEmpty() -> {
            EmptyStateCard(
                stringResource(Res.string.insights_trends_no_spending),
                stringResource(Res.string.insights_trends_no_spending_detail, state.selectedMonth),
            )
        }

        else -> {
            CategoryTrendsSection(state, report, names, baseline, comparedWith, onOpenCategoryActivity)
        }
    }
}

/** This month's spending total and how it compares with the baseline. */
@Composable
private fun SpendingTrendsHeadline(
    state: AppState,
    report: TrendReport,
    comparedWith: String,
) {
    val palette = tandemPalette
    Column(verticalArrangement = Arrangement.spacedBy(TandemSpacing.extraSmall)) {
        Text(
            stringResource(Res.string.insights_trends_spent_in, state.selectedMonth),
            color = palette.muted,
            fontSize = TandemTypography.body,
        )
        Text(
            amountAnnotatedString(state.maskedCurrency(report.total.currentMinor)),
            color = palette.text,
            fontSize = TandemTypography.heroTitle,
            fontWeight = FontWeight.SemiBold,
            fontFamily = tandemAlloFamily(),
            style = tabularTextStyle,
        )
        if (report.baselineMonths > 0) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(TandemSpacing.small)) {
                TrendBadge(report.total.direction, report.total.changeBasisPoints)
                Text(
                    amountAnnotatedString(changeSentence(state, report.total.changeMinor, report.total.direction, comparedWith)),
                    color = palette.muted,
                    fontSize = TandemTypography.compactBody,
                    style = tabularTextStyle,
                )
            }
        }
    }
}

/** Each category's spending this month against the baseline. */
@Composable
private fun CategoryTrendsSection(
    state: AppState,
    report: TrendReport,
    names: RecordNames,
    baseline: TrendBaseline,
    comparedWith: String,
    onOpenCategoryActivity: (categoryId: String, categoryName: String) -> Unit,
) {
    val palette = tandemPalette
    val up = report.categories.count { it.direction == TrendDirection.UP }
    val down = report.categories.count { it.direction == TrendDirection.DOWN }
    val baselineAmount =
        when (baseline) {
            TrendBaseline.LAST_MONTH -> Res.string.insights_trends_amount_last_month
            else -> Res.string.insights_trends_amount_on_average
        }
    SectionCard(
        stringResource(Res.string.insights_by_category),
        stringResource(Res.string.insights_trends_up_down, up, down, comparedWith),
    ) {
        report.categories.forEachIndexed { index, trend ->
            if (index > 0) DividerLine()
            val name = names.category(trend.categoryId)
            ListRow(
                name,
                stringResource(baselineAmount, state.maskedCurrency(trend.baselineMinor)),
                leading = RowLeading.Category(trend.categoryId, name),
                onClick = { onOpenCategoryActivity(trend.categoryId, name) },
                trailingContent = {
                    Column(
                        horizontalAlignment = Alignment.End,
                        verticalArrangement = Arrangement.spacedBy(TandemSpacing.xxSmall),
                    ) {
                        Text(
                            amountAnnotatedString(state.maskedCurrency(trend.currentMinor)),
                            color = palette.text,
                            fontSize = TandemTypography.body,
                            fontWeight = FontWeight.Medium,
                            style = tabularTextStyle,
                        )
                        TrendBadge(trend.direction, trend.changeBasisPoints)
                    }
                },
            )
        }
    }
}

@Composable
private fun changeSentence(
    state: AppState,
    changeMinor: Long,
    direction: TrendDirection,
    comparedWith: String,
): String =
    when (direction) {
        TrendDirection.FLAT -> stringResource(Res.string.insights_trends_in_line, comparedWith)
        TrendDirection.UP -> stringResource(Res.string.insights_trends_more_than, state.maskedCurrency(changeMinor), comparedWith)
        TrendDirection.DOWN -> stringResource(Res.string.insights_trends_less_than, state.maskedCurrency(-changeMinor), comparedWith)
    }
