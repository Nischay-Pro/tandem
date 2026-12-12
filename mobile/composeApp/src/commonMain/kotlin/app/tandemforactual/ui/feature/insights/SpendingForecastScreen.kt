@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.insights
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import app.tandemforactual.data.planning.CategoryForecast
import app.tandemforactual.data.planning.ForecastBasis
import app.tandemforactual.data.planning.ForecastStatus
import app.tandemforactual.data.planning.SpendingForecast
import app.tandemforactual.data.planning.SpendingInsights
import app.tandemforactual.ui.core.format.daysInMonth
import app.tandemforactual.ui.core.format.platformTodayIsoDate
import app.tandemforactual.ui.core.format.reportMonthLabel
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveBudgetMonthSummary
import app.tandemforactual.ui.core.state.RecordNames
import app.tandemforactual.ui.core.state.formatLiveDate
import app.tandemforactual.ui.core.state.incomeCategoryIds
import app.tandemforactual.ui.core.state.maskedCurrency
import app.tandemforactual.ui.core.state.offBudgetAccountIds
import app.tandemforactual.ui.core.state.rememberBudgetTransactions
import app.tandemforactual.ui.core.state.rememberRecordNames
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.feedback.EmptyStateCard
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.feedback.LoadState
import app.tandemforactual.ui.design.feedback.LoadingContent
import app.tandemforactual.ui.design.feedback.ProgressBar
import app.tandemforactual.ui.design.money.tabularTextStyle
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.rows.LabelAndValue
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
import app.tandemforactual.ui.generated.resources.insights_forecast_all_on_pace
import app.tandemforactual.ui.generated.resources.insights_forecast_already_over
import app.tandemforactual.ui.generated.resources.insights_forecast_budgeted
import app.tandemforactual.ui.generated.resources.insights_forecast_by_category_detail
import app.tandemforactual.ui.generated.resources.insights_forecast_could_end_over
import app.tandemforactual.ui.generated.resources.insights_forecast_from_history
import app.tandemforactual.ui.generated.resources.insights_forecast_from_pace
import app.tandemforactual.ui.generated.resources.insights_forecast_from_today
import app.tandemforactual.ui.generated.resources.insights_forecast_from_today_detail
import app.tandemforactual.ui.generated.resources.insights_forecast_heads_up
import app.tandemforactual.ui.generated.resources.insights_forecast_may_overspend
import app.tandemforactual.ui.generated.resources.insights_forecast_note
import app.tandemforactual.ui.generated.resources.insights_forecast_nothing
import app.tandemforactual.ui.generated.resources.insights_forecast_nothing_detail
import app.tandemforactual.ui.generated.resources.insights_forecast_on_pace
import app.tandemforactual.ui.generated.resources.insights_forecast_projected_budgeted
import app.tandemforactual.ui.generated.resources.insights_forecast_run_out_early
import app.tandemforactual.ui.generated.resources.insights_forecast_run_out_month_end
import app.tandemforactual.ui.generated.resources.insights_forecast_show_this_month
import app.tandemforactual.ui.generated.resources.insights_forecast_spent
import app.tandemforactual.ui.generated.resources.insights_forecast_spent_so_far
import app.tandemforactual.ui.generated.resources.insights_nothing_budgeted
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** Where this month’s spending is heading, per category and in total, and which budgets look set to run out. */
@Composable
internal fun SpendingForecastScreen(
    state: AppState,
    mobileSession: TandemMobileSession,
    month: LiveBudgetMonthSummary?,
) {
    val today = platformTodayIsoDate()
    val thisMonth = today.take(7)
    if (state.selectedMonthId != thisMonth) {
        PageColumn(verticalSpacing = TandemSpacing.large) {
            EmptyStateCard(
                stringResource(Res.string.insights_forecast_from_today),
                stringResource(Res.string.insights_forecast_from_today_detail),
            )
            TandemActionButton(
                stringResource(Res.string.insights_forecast_show_this_month),
                TandemActionButtonTone.PRIMARY,
                Modifier.fillMaxWidth(),
            ) {
                state.selectedMonthId = thisMonth
                state.selectedMonth = reportMonthLabel(thisMonth)
            }
        }
        return
    }
    val transactions = rememberBudgetTransactions(state, mobileSession)
    val names = mobileSession.rememberRecordNames()
    val income = remember(mobileSession.categoryRecords, mobileSession.categoryGroupRecords) { mobileSession.incomeCategoryIds() }
    val offBudget = remember(mobileSession.accountRecords) { mobileSession.offBudgetAccountIds() }
    val limits =
        remember(month) {
            month
                ?.groups
                .orEmpty()
                .filterNot { it.isIncome }
                .flatMap { it.categories }
                .associate { it.id to it.balanceMinor - it.activityMinor }
                .filterValues { it > 0 }
        }
    val forecast =
        remember(transactions, income, offBudget, limits, today) {
            transactions?.let { SpendingInsights.forecast(SpendingInsights.entries(it, income, offBudget), thisMonth, today, limits) }
        }
    LoadingContent(
        LoadState.of(forecast?.takeIf { month != null }),
        Modifier.fillMaxSize(),
        loading = { PageColumn(verticalSpacing = TandemSpacing.large) { SkeletonRows() } },
    ) { ForecastPage(state, it, names) }
}

@Composable
private fun ForecastPage(
    state: AppState,
    forecast: SpendingForecast,
    names: RecordNames,
) {
    val palette = tandemPalette
    val atRisk = forecast.categories.filter { it.status != ForecastStatus.ON_TRACK }.sortedBy { it.runOutDate ?: "" }
    val shown = forecast.categories.sortedByDescending { it.projectedMinor }
    PageColumns(
        primary = {
            ForecastHeadline(state, forecast)
            if (atRisk.isEmpty() && forecast.categories.isNotEmpty()) {
                InlineMessage(stringResource(Res.string.insights_forecast_all_on_pace), InlineMessageKind.SUCCESS)
            }
            if (atRisk.isNotEmpty()) ForecastHeadsUp(state, atRisk, names, forecast.daysInMonth)
        },
        secondary = {
            if (shown.isEmpty()) {
                EmptyStateCard(
                    stringResource(Res.string.insights_forecast_nothing),
                    stringResource(Res.string.insights_forecast_nothing_detail),
                )
            } else {
                SectionCard(
                    stringResource(Res.string.insights_by_category),
                    stringResource(Res.string.insights_forecast_by_category_detail),
                ) {
                    shown.forEachIndexed { index, category ->
                        if (index > 0) DividerLine()
                        ForecastRow(state, names.category(category.categoryId), category)
                    }
                }
            }
            Text(
                stringResource(Res.string.insights_forecast_note),
                color = palette.muted,
                fontSize = TandemTypography.label,
            )
        },
    )
}

/** The projected total, what's been spent, the days left and the budget bar. */
@Composable
private fun ForecastHeadline(
    state: AppState,
    forecast: SpendingForecast,
) {
    val palette = tandemPalette
    val daysLeft = forecast.daysInMonth - forecast.dayOfMonth
    val overBudget = forecast.limitMinor > 0 && forecast.budgetedProjectedMinor > forecast.limitMinor
    Column(verticalArrangement = Arrangement.spacedBy(TandemSpacing.extraSmall)) {
        Text(stringResource(Res.string.insights_forecast_on_pace), color = palette.muted, fontSize = TandemTypography.body)
        Text(
            state.maskedCurrency(forecast.projectedMinor),
            color = if (overBudget) palette.negative else palette.text,
            fontSize = TandemTypography.heroTitle,
            fontWeight = FontWeight.SemiBold,
            fontFamily = tandemAlloFamily(),
            style = tabularTextStyle,
        )
        Text(
            pluralStringResource(Res.plurals.insights_forecast_spent_so_far, daysLeft, state.maskedCurrency(forecast.spentMinor), daysLeft),
            color = palette.muted,
            fontSize = TandemTypography.compactBody,
            style = tabularTextStyle,
        )
    }
    if (forecast.limitMinor > 0) {
        Column(verticalArrangement = Arrangement.spacedBy(TandemSpacing.small)) {
            val scale = maxOf(forecast.budgetedProjectedMinor, forecast.limitMinor).toFloat()
            ProgressBar(
                forecast.budgetedProjectedMinor / scale,
                if (overBudget) palette.negative else palette.accent,
                marker = forecast.limitMinor / scale,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(Res.string.insights_forecast_projected_budgeted, state.maskedCurrency(forecast.budgetedProjectedMinor)),
                    Modifier.weight(1f),
                    color = palette.muted,
                    fontSize = TandemTypography.caption,
                    style = tabularTextStyle,
                )
                Text(
                    stringResource(Res.string.insights_forecast_budgeted, state.maskedCurrency(forecast.limitMinor)),
                    color = palette.muted,
                    fontSize = TandemTypography.caption,
                    style = tabularTextStyle,
                )
            }
        }
    }
}

/** Warnings for categories that may overspend. */
@Composable
private fun ForecastHeadsUp(
    state: AppState,
    atRisk: List<CategoryForecast>,
    names: RecordNames,
    daysInMonth: Int,
) {
    val palette = tandemPalette
    SectionCard(
        stringResource(Res.string.insights_forecast_heads_up),
        pluralStringResource(Res.plurals.insights_forecast_may_overspend, atRisk.size, atRisk.size),
    ) {
        atRisk.forEachIndexed { index, category ->
            if (index > 0) DividerLine()
            Text(
                warning(state, names.category(category.categoryId), category, daysInMonth),
                Modifier.fillMaxWidth().padding(horizontal = TandemSpacing.large, vertical = TandemSpacing.medium),
                color = palette.text,
                fontSize = TandemTypography.body,
            )
        }
    }
}

@Composable
private fun ForecastRow(
    state: AppState,
    name: String,
    category: CategoryForecast,
) {
    val palette = tandemPalette
    val limit = category.limitMinor
    val color =
        when (category.status) {
            ForecastStatus.OVER -> palette.negative
            ForecastStatus.AT_RISK -> palette.warning
            ForecastStatus.ON_TRACK -> palette.accent
        }
    Column(
        Modifier.fillMaxWidth().padding(horizontal = TandemSpacing.large, vertical = TandemSpacing.medium),
        verticalArrangement = Arrangement.spacedBy(TandemSpacing.small),
    ) {
        LabelAndValue(
            value = {
                Text(
                    state.maskedCurrency(category.projectedMinor),
                    color = if (category.status == ForecastStatus.ON_TRACK) palette.text else color,
                    fontSize = TandemTypography.body,
                    fontWeight = FontWeight.Medium,
                    style = tabularTextStyle,
                )
            },
        ) {
            Text(name, color = palette.text, fontSize = TandemTypography.body)
        }
        val scale = maxOf(category.projectedMinor, limit ?: 0, 1).toFloat()
        ProgressBar(category.spentMinor / scale, color, marker = limit?.let { it / scale })
        Text(
            listOfNotNull(
                stringResource(Res.string.insights_forecast_spent, state.maskedCurrency(category.spentMinor)),
                limit?.let { stringResource(Res.string.insights_forecast_budgeted, state.maskedCurrency(it)) }
                    ?: stringResource(Res.string.insights_nothing_budgeted),
                when (category.basis) {
                    ForecastBasis.HISTORY -> {
                        pluralStringResource(Res.plurals.insights_forecast_from_history, category.historyMonths, category.historyMonths)
                    }

                    ForecastBasis.PACE -> {
                        stringResource(Res.string.insights_forecast_from_pace)
                    }

                    ForecastBasis.FINAL -> {
                        null
                    }
                },
            ).joinToString(" · "),
            color = palette.muted,
            fontSize = TandemTypography.caption,
            style = tabularTextStyle,
        )
    }
}

@Composable
private fun warning(
    state: AppState,
    name: String,
    category: CategoryForecast,
    daysInMonth: Int,
): String {
    val limit = category.limitMinor ?: 0
    val runOut = category.runOutDate
    return when {
        category.status == ForecastStatus.OVER -> {
            stringResource(Res.string.insights_forecast_already_over, name, state.maskedCurrency(category.spentMinor - limit))
        }

        runOut != null -> {
            val early = daysInMonth - runOut.substring(8, 10).toInt()
            val over = state.maskedCurrency(category.projectedMinor - limit)
            if (early <= 0) {
                stringResource(Res.string.insights_forecast_run_out_month_end, name, over)
            } else {
                pluralStringResource(Res.plurals.insights_forecast_run_out_early, early, name, formatLiveDate(runOut), early, over)
            }
        }

        else -> {
            stringResource(Res.string.insights_forecast_could_end_over, name, state.maskedCurrency(category.projectedMinor - limit))
        }
    }
}
