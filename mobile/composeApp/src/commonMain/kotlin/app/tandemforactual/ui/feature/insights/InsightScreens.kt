@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.insights
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.tandemforactual.data.actual.ActualDates
import app.tandemforactual.data.database.SearchableBudgetTransaction
import app.tandemforactual.data.planning.CashFlow
import app.tandemforactual.data.planning.CashFlowProjection
import app.tandemforactual.ui.core.format.budgetCurrencyConverter
import app.tandemforactual.ui.core.format.maskedScheduledAmount
import app.tandemforactual.ui.core.format.missingRateCurrencies
import app.tandemforactual.ui.core.format.platformTodayIsoDate
import app.tandemforactual.ui.core.format.rememberTodayIsoDate
import app.tandemforactual.ui.core.format.transactionDateLabels
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppCounting
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveAccountSummary
import app.tandemforactual.ui.core.state.LiveBudgetMonthSummary
import app.tandemforactual.ui.core.state.LiveCategorySummary
import app.tandemforactual.ui.core.state.LiveScheduleSummary
import app.tandemforactual.ui.core.state.RecordNames
import app.tandemforactual.ui.core.state.TransactionItem
import app.tandemforactual.ui.core.state.categoryIconFor
import app.tandemforactual.ui.core.state.formatLiveDate
import app.tandemforactual.ui.core.state.maskedCurrency
import app.tandemforactual.ui.core.state.produceLoadState
import app.tandemforactual.ui.core.state.rememberAppCounting
import app.tandemforactual.ui.core.state.rememberBudgetTransactions
import app.tandemforactual.ui.core.state.rememberBuiltCounting
import app.tandemforactual.ui.core.state.rememberRecordNames
import app.tandemforactual.ui.core.state.selectedSpendingPeriod
import app.tandemforactual.ui.core.state.selectedSpendingPeriodLabel
import app.tandemforactual.ui.core.ui.CountingNotes
import app.tandemforactual.ui.core.ui.MissingRatesMessage
import app.tandemforactual.ui.core.ui.ScheduleActionsSheet
import app.tandemforactual.ui.core.ui.maskedName
import app.tandemforactual.ui.core.ui.overdueBadge
import app.tandemforactual.ui.core.ui.overdueSubtitle
import app.tandemforactual.ui.core.ui.rememberScheduleActionsSheetState
import app.tandemforactual.ui.design.cards.StatTile
import app.tandemforactual.ui.design.cards.StatTileRow
import app.tandemforactual.ui.design.charts.AreaChart
import app.tandemforactual.ui.design.feedback.EmptyStateCard
import app.tandemforactual.ui.design.feedback.ErrorState
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.feedback.LoadingContent
import app.tandemforactual.ui.design.inputs.WrappingFilterPills
import app.tandemforactual.ui.design.money.amountColor
import app.tandemforactual.ui.design.money.tabularTextStyle
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.rows.LabelAndValue
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.ListRowOptions
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.design.rows.SkeletonRows
import app.tandemforactual.ui.design.templates.PageColumn
import app.tandemforactual.ui.design.templates.PageColumns
import app.tandemforactual.ui.design.theme.TandemIconSize
import app.tandemforactual.ui.design.theme.TandemShapes
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemAlloFamily
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.insights_balance_dips
import app.tandemforactual.ui.generated.resources.insights_biggest_purchases
import app.tandemforactual.ui.generated.resources.insights_cash_flow_note
import app.tandemforactual.ui.generated.resources.insights_cash_flow_today
import app.tandemforactual.ui.generated.resources.insights_coming_up
import app.tandemforactual.ui.generated.resources.insights_days
import app.tandemforactual.ui.generated.resources.insights_deposits
import app.tandemforactual.ui.generated.resources.insights_forecast_budgeted
import app.tandemforactual.ui.generated.resources.insights_in_days
import app.tandemforactual.ui.generated.resources.insights_money_in
import app.tandemforactual.ui.generated.resources.insights_money_out
import app.tandemforactual.ui.generated.resources.insights_month_in_review
import app.tandemforactual.ui.generated.resources.insights_no_scheduled
import app.tandemforactual.ui.generated.resources.insights_no_scheduled_detail
import app.tandemforactual.ui.generated.resources.insights_nothing_budgeted
import app.tandemforactual.ui.generated.resources.insights_nothing_recorded
import app.tandemforactual.ui.generated.resources.insights_nothing_recorded_detail
import app.tandemforactual.ui.generated.resources.insights_overspent
import app.tandemforactual.ui.generated.resources.insights_overspent_more
import app.tandemforactual.ui.generated.resources.insights_projected_balance
import app.tandemforactual.ui.generated.resources.insights_purchases
import app.tandemforactual.ui.generated.resources.insights_saved_amount
import app.tandemforactual.ui.generated.resources.insights_scheduled_next
import app.tandemforactual.ui.generated.resources.insights_spent_more_than_earned
import app.tandemforactual.ui.generated.resources.insights_where_it_went
import app.tandemforactual.ui.generated.resources.insights_where_it_went_detail
import app.tandemforactual.ui.generated.resources.loading_content_failed
import app.tandemforactual.ui.generated.resources.report_view_transactions
import com.composables.icons.lucide.CalendarClock
import com.composables.icons.lucide.ChevronRight
import com.composables.icons.lucide.Lucide
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * Projects the on-budget balance forward from today using the budget's schedules, and warns before it dips below zero.
 * It starts, as Actual's forecast does, from the on-budget money at the end of today and adds transactions already
 * entered for later days on their dates.
 */
@Composable
internal fun CashFlowScreen(
    state: AppState,
    mobileSession: TandemMobileSession,
    navigation: AppNavigation,
    liveAccounts: List<LiveAccountSummary>,
    schedules: List<LiveScheduleSummary>,
) {
    var horizon by rememberSaveable { mutableStateOf(60) }
    var scrub by remember(horizon) { mutableStateOf<Int?>(null) }
    val today = platformTodayIsoDate()
    val converter = mobileSession.budgetCurrencyConverter(state)
    val onBudget = liveAccounts.filter { !it.offBudget && !it.closed }
    val accounts = remember(onBudget, converter) { converter.inBudgetCurrency(onBudget) }
    val forecast = rememberBuiltCounting(state, mobileSession)?.forecastStart
    if (forecast == null) {
        PageColumn(verticalSpacing = TandemSpacing.large) { SkeletonRows() }
        return
    }
    val start = forecast.balance.totalMinor
    val end = ActualDates.addDays(today, horizon)
    val events =
        remember(schedules, accounts, today, end, converter) {
            cashFlowEvents(schedules, accounts, today, end) { accountId, amount ->
                if (accountId == null) amount else converter.convert(accountId, amount)
            }
        }
    val dated = remember(forecast, events) { events.map { it.date to it.amountMinor } + forecast.posted }
    val projection = remember(start, dated, horizon) { CashFlow.project(start, today, horizon, dated) }
    val sheet = rememberScheduleActionsSheetState(state.selectedBudgetId)
    PageColumns(
        primary = {
            CashFlowHeadline(state, today, horizon, scrub, projection, start, accounts.size)
            AreaChart(
                projection.daily,
                pluralStringResource(Res.plurals.insights_projected_balance, horizon, horizon),
                selected = scrub,
                accessibilityPointDescription = { index ->
                    "${formatLiveDate(ActualDates.addDays(today, index))}, ${state.maskedCurrency(projection.daily[index])}"
                },
                valueLabel = { state.maskedCurrency(it) },
                edgeLabels = formatLiveDate(today) to formatLiveDate(end),
                onScrub = { scrub = it },
            )
            WrappingFilterPills(
                CASH_FLOW_HORIZON_DAYS.map { it to pluralStringResource(Res.plurals.insights_days, it, it) },
                horizon,
                { horizon = it },
            )
            if (projection.lowestMinor < 0) {
                InlineMessage(
                    stringResource(
                        Res.string.insights_balance_dips,
                        state.maskedCurrency(projection.lowestMinor),
                        formatLiveDate(projection.lowestDate),
                    ),
                    InlineMessageKind.WARNING,
                )
            }
            MissingRatesMessage(forecast.balance.missingRateCurrencies)
            BalanceProjectionSection(state, mobileSession, ProjectionStart(accounts, start, forecast.posted), schedules, converter)
        },
        secondary = { CashFlowEvents(state, events, horizon, sheet::open) },
    )
    ScheduleActionsSheet(state, mobileSession, navigation, schedules, sheet)
}

/** The projected balance at the end of the horizon, or on the scrubbed day, and today's starting balance. */
@Composable
private fun CashFlowHeadline(
    state: AppState,
    today: String,
    horizon: Int,
    scrub: Int?,
    projection: CashFlowProjection,
    start: Long,
    accountCount: Int,
) {
    val palette = tandemPalette
    Column(verticalArrangement = Arrangement.spacedBy(TandemSpacing.extraSmall)) {
        Text(
            if (scrub != null) {
                formatLiveDate(ActualDates.addDays(today, scrub))
            } else {
                pluralStringResource(Res.plurals.insights_in_days, horizon, horizon)
            },
            color = palette.muted,
            fontSize = TandemTypography.body,
        )
        Text(
            state.maskedCurrency(projection.daily[scrub ?: projection.daily.lastIndex]),
            color = palette.text,
            fontSize = TandemTypography.heroTitle,
            fontWeight = FontWeight.SemiBold,
            fontFamily = tandemAlloFamily(),
            style = tabularTextStyle,
        )
        Text(
            pluralStringResource(Res.plurals.insights_cash_flow_today, accountCount, state.maskedCurrency(start), accountCount),
            color = palette.muted,
            fontSize = TandemTypography.compactBody,
            style = tabularTextStyle,
        )
    }
}

/** The scheduled transactions inside the horizon, and how the projection treats them. */
@Composable
private fun CashFlowEvents(
    state: AppState,
    events: List<FlowEvent>,
    horizon: Int,
    openSchedule: (String) -> Unit,
) {
    if (events.isEmpty()) {
        EmptyStateCard(stringResource(Res.string.insights_no_scheduled), stringResource(Res.string.insights_no_scheduled_detail))
    } else {
        SectionCard(
            stringResource(Res.string.insights_coming_up),
            pluralStringResource(Res.plurals.insights_scheduled_next, events.size, events.size, horizon),
        ) {
            events.take(MAX_FLOW_ROWS).forEachIndexed { index, event ->
                if (index > 0) DividerLine()
                val overdueSince = event.overdueSince
                ListRow(
                    event.name,
                    if (overdueSince != null) overdueSubtitle(overdueSince) else formatLiveDate(event.date),
                    state.maskedScheduledAmount(event.amountMinor, event.incoming),
                    leading = RowLeading.Payee(event.name, Lucide.CalendarClock),
                    options =
                        ListRowOptions(
                            trailingColor = amountColor(event.incoming),
                            badge = overdueSince?.let { overdueBadge() },
                        ),
                    onClick = event.onTap(openSchedule),
                )
            }
        }
    }
    InlineMessage(stringResource(Res.string.insights_cash_flow_note), InlineMessageKind.INFO)
}

private const val MAX_FLOW_ROWS = 40

private val CASH_FLOW_HORIZON_DAYS = listOf(30, 60, 90)

private const val MAX_NAMED_OVERSPENT = 3

private const val MIN_SPENDING_BAR_FRACTION = 0.02f

private val SPENDING_BAR_HEIGHT = 6.dp

private data class ReviewInputs(
    val counting: AppCounting,
    val records: List<SearchableBudgetTransaction>,
    val names: RecordNames,
    val month: LiveBudgetMonthSummary,
)

private class MonthReview(
    val figures: MonthReviewFigures,
    val biggest: List<TransactionItem>,
)

/** A look back at the selected month: what came in, what went out, where it went, and the biggest purchases. */
@Composable
internal fun MonthlyReviewScreen(
    state: AppState,
    mobileSession: TandemMobileSession,
    month: LiveBudgetMonthSummary?,
    onOpenCategoryActivity: (categoryId: String, categoryName: String) -> Unit,
) {
    val records = rememberBudgetTransactions(state, mobileSession)
    val names = mobileSession.rememberRecordNames()
    val todayIso = rememberTodayIsoDate()
    val dateLabels = transactionDateLabels()
    val counting = rememberAppCounting(state, mobileSession)
    val period = state.selectedSpendingPeriod(todayIso)
    val inputs = if (counting != null && records != null && month != null) ReviewInputs(counting, records, names, month) else null
    val (review, retry) =
        produceLoadState(inputs, period, todayIso, dateLabels) { given ->
            val window = given.counting.window(period, todayIso)
            MonthReview(
                given.counting.monthReviewFigures(window, given.month),
                given.counting.biggestPurchaseItems(window, given.records, given.names, todayIso, dateLabels),
            )
        }
    LoadingContent(
        review.value,
        Modifier.fillMaxSize(),
        loading = { PageColumn(verticalSpacing = TandemSpacing.large) { SkeletonRows() } },
        error = {
            PageColumn(
                verticalSpacing = TandemSpacing.large,
            ) { ErrorState(stringResource(Res.string.loading_content_failed), retry) }
        },
    ) { loaded ->
        MonthlyReviewContent(state, month, loaded.figures, loaded.biggest, onOpenCategoryActivity)
    }
}

@Composable
private fun MonthlyReviewContent(
    state: AppState,
    month: LiveBudgetMonthSummary?,
    figures: MonthReviewFigures,
    biggest: List<TransactionItem>,
    onOpenCategoryActivity: (categoryId: String, categoryName: String) -> Unit,
) {
    val overspent =
        month
            ?.groups
            .orEmpty()
            .filterNot { it.isIncome }
            .flatMap { it.categories }
            .filter { it.balanceMinor < 0 }
    val top = figures.topCategories
    PageColumns(
        primary = {
            MonthReviewHeadline(state, figures.incomeMinor, figures.spentMinor)
            MoneyInOutTiles(state, figures.incomeMinor, figures.deposits, figures.spentMinor, figures.purchases)
            CountingNotes(state, figures.flows.uncategorizedOutflow, figures.flows.unconverted)
            if (overspent.isNotEmpty()) {
                InlineMessage(
                    pluralStringResource(
                        if (overspent.size > MAX_NAMED_OVERSPENT) Res.plurals.insights_overspent_more else Res.plurals.insights_overspent,
                        overspent.size,
                        overspent.size,
                        overspent.take(MAX_NAMED_OVERSPENT).map { maskedName(it.name) }.joinToString(),
                    ),
                    InlineMessageKind.WARNING,
                )
            }
            if (top.isNotEmpty()) {
                WhereItWentSection(state, top, onOpenCategoryActivity)
            }
        },
        secondary = {
            if (biggest.isNotEmpty()) {
                BiggestPurchasesSection(state, biggest)
            }
            if (figures.countedRows == 0) {
                EmptyStateCard(
                    stringResource(Res.string.insights_nothing_recorded),
                    stringResource(Res.string.insights_nothing_recorded_detail, state.selectedSpendingPeriodLabel(rememberTodayIsoDate())),
                )
            }
        },
    )
}

@Composable
private fun MoneyInOutTiles(
    state: AppState,
    income: Long,
    deposits: Int,
    spent: Long,
    purchases: Int,
) {
    StatTileRow {
        StatTile(
            stringResource(Res.string.insights_money_in),
            state.maskedCurrency(income),
            pluralStringResource(Res.plurals.insights_deposits, deposits, deposits),
            Modifier.weight(1f),
            amount = true,
        )
        StatTile(
            stringResource(Res.string.insights_money_out),
            state.maskedCurrency(spent),
            pluralStringResource(Res.plurals.insights_purchases, purchases, purchases),
            Modifier.weight(1f),
            amount = true,
        )
    }
}

@Composable
private fun BiggestPurchasesSection(
    state: AppState,
    biggest: List<TransactionItem>,
) {
    SectionCard(stringResource(Res.string.insights_biggest_purchases), null) {
        biggest.forEachIndexed { index, item ->
            if (index > 0) DividerLine()
            ListRow(
                item.payee,
                "${item.category} · ${item.dateLabel}",
                state.maskedCurrency(item.amountMinorUnits),
                options = ListRowOptions(showChevron = false),
                leading = RowLeading.Payee(item.payee, state.categoryIconFor(item)),
            )
        }
    }
}

/** The month's name and whether it saved or overspent overall. */
@Composable
private fun MonthReviewHeadline(
    state: AppState,
    income: Long,
    spent: Long,
) {
    val palette = tandemPalette
    Column(verticalArrangement = Arrangement.spacedBy(TandemSpacing.extraSmall)) {
        Text(
            stringResource(Res.string.insights_month_in_review, state.selectedSpendingPeriodLabel(rememberTodayIsoDate())),
            color = palette.muted,
            fontSize = TandemTypography.body,
        )
        Text(
            if (income >=
                spent
            ) {
                stringResource(Res.string.insights_saved_amount, state.maskedCurrency(income - spent))
            } else {
                stringResource(Res.string.insights_spent_more_than_earned, state.maskedCurrency(spent - income))
            },
            color = palette.text,
            fontSize = TandemTypography.heroTitle,
            lineHeight = TandemTypography.headingLineHeight * 1.2f,
            fontWeight = FontWeight.SemiBold,
            fontFamily = tandemAlloFamily(),
            style = tabularTextStyle,
        )
    }
}

/** The top spending categories, each with a bar against the largest. */
@Composable
private fun WhereItWentSection(
    state: AppState,
    top: List<LiveCategorySummary>,
    onOpenCategoryActivity: (categoryId: String, categoryName: String) -> Unit,
) {
    val palette = tandemPalette
    val viewLabel = stringResource(Res.string.report_view_transactions)
    SectionCard(stringResource(Res.string.insights_where_it_went), stringResource(Res.string.insights_where_it_went_detail)) {
        val largest = -top.first().activityMinor
        top.forEachIndexed { index, category ->
            if (index > 0) DividerLine()
            val used = -category.activityMinor
            Column(
                Modifier
                    .fillMaxWidth()
                    .clickable(role = Role.Button, onClickLabel = viewLabel) { onOpenCategoryActivity(category.id, category.name) }
                    .padding(horizontal = TandemSpacing.large, vertical = TandemSpacing.medium),
                verticalArrangement = Arrangement.spacedBy(TandemSpacing.extraSmall + TandemSpacing.xxSmall),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    LabelAndValue(
                        Modifier.weight(1f),
                        value = {
                            Text(
                                state.maskedCurrency(used),
                                color = palette.text,
                                fontSize = TandemTypography.body,
                                fontWeight = FontWeight.Medium,
                                style = tabularTextStyle,
                            )
                        },
                    ) {
                        Text(maskedName(category.name), color = palette.text, fontSize = TandemTypography.body)
                    }
                    Icon(
                        Lucide.ChevronRight,
                        contentDescription = null,
                        modifier = Modifier.padding(start = TandemSpacing.extraSmall).size(TandemIconSize.medium),
                        tint = palette.muted,
                    )
                }
                SpendingBar(used.toFloat() / largest, overspent = category.balanceMinor < 0)
                Text(
                    if (category.assignedMinor >
                        0
                    ) {
                        stringResource(Res.string.insights_forecast_budgeted, state.maskedCurrency(category.assignedMinor))
                    } else {
                        stringResource(Res.string.insights_nothing_budgeted)
                    },
                    color = palette.muted,
                    fontSize = TandemTypography.caption,
                    style = tabularTextStyle,
                )
            }
        }
    }
}

@Composable
private fun SpendingBar(
    share: Float,
    overspent: Boolean,
) {
    val palette = tandemPalette
    Box(
        Modifier
            .fillMaxWidth()
            .height(SPENDING_BAR_HEIGHT)
            .clip(RoundedCornerShape(TandemShapes.pill))
            .background(palette.raised),
    ) {
        Box(
            Modifier
                .fillMaxWidth(share.coerceIn(MIN_SPENDING_BAR_FRACTION, 1f))
                .height(SPENDING_BAR_HEIGHT)
                .clip(RoundedCornerShape(TandemShapes.pill))
                .background(if (overspent) palette.negative else palette.accent),
        )
    }
}
