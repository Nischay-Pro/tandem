@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.insights

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.tandemforactual.data.counting.AccountClass
import app.tandemforactual.data.planning.CryptoMath
import app.tandemforactual.data.planning.DebtInput
import app.tandemforactual.data.planning.DebtKind
import app.tandemforactual.data.planning.Holding
import app.tandemforactual.data.planning.HoldingsMath
import app.tandemforactual.data.planning.PlanningMath
import app.tandemforactual.data.planning.cryptoHoldings
import app.tandemforactual.ui.core.format.budgetCurrencyCode
import app.tandemforactual.ui.core.format.budgetCurrencyConverter
import app.tandemforactual.ui.core.format.daysInMonth
import app.tandemforactual.ui.core.format.formatShortMonthName
import app.tandemforactual.ui.core.format.platformTodayIsoDate
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveAccountSummary
import app.tandemforactual.ui.core.state.LiveBudgetMonthSummary
import app.tandemforactual.ui.core.state.formatLiveDate
import app.tandemforactual.ui.core.state.maskedCurrency
import app.tandemforactual.ui.core.state.planningInputs
import app.tandemforactual.ui.core.state.produceLoadState
import app.tandemforactual.ui.core.state.rememberAppCounting
import app.tandemforactual.ui.core.state.rememberRecordNames
import app.tandemforactual.ui.core.ui.MissingRatesMessage
import app.tandemforactual.ui.core.ui.maskedName
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.cards.StatTile
import app.tandemforactual.ui.design.cards.StatTileRow
import app.tandemforactual.ui.design.cards.SurfaceCard
import app.tandemforactual.ui.design.feedback.EmptyStateCard
import app.tandemforactual.ui.design.feedback.ErrorState
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.feedback.LoadState
import app.tandemforactual.ui.design.feedback.LoadingContent
import app.tandemforactual.ui.design.inputs.WrappingFilterPills
import app.tandemforactual.ui.design.money.tabularTextStyle
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.design.rows.SectionCardBody
import app.tandemforactual.ui.design.rows.SkeletonRows
import app.tandemforactual.ui.design.templates.PageColumn
import app.tandemforactual.ui.design.theme.TandemIconSize
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemAlloFamily
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.feature.planning.debtPayoffExtra
import app.tandemforactual.ui.feature.planning.debtPayoffExtraSteps
import app.tandemforactual.ui.feature.retirement.RetirementGlance
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.insights_year_review_biggest_purchase
import app.tandemforactual.ui.generated.resources.insights_year_review_brokerage
import app.tandemforactual.ui.generated.resources.insights_year_review_brokerage_holdings
import app.tandemforactual.ui.generated.resources.insights_year_review_brokerage_holdings_total
import app.tandemforactual.ui.generated.resources.insights_year_review_by_category
import app.tandemforactual.ui.generated.resources.insights_year_review_by_payee
import app.tandemforactual.ui.generated.resources.insights_year_review_category_month
import app.tandemforactual.ui.generated.resources.insights_year_review_crypto_accounts
import app.tandemforactual.ui.generated.resources.insights_year_review_crypto_holdings
import app.tandemforactual.ui.generated.resources.insights_year_review_crypto_holdings_total
import app.tandemforactual.ui.generated.resources.insights_year_review_day_payments
import app.tandemforactual.ui.generated.resources.insights_year_review_debt_accounts
import app.tandemforactual.ui.generated.resources.insights_year_review_debt_plan_partial
import app.tandemforactual.ui.generated.resources.insights_year_review_debt_plan_ready
import app.tandemforactual.ui.generated.resources.insights_year_review_debt_plan_unavailable
import app.tandemforactual.ui.generated.resources.insights_year_review_empty
import app.tandemforactual.ui.generated.resources.insights_year_review_empty_detail
import app.tandemforactual.ui.generated.resources.insights_year_review_full_year
import app.tandemforactual.ui.generated.resources.insights_year_review_highest_month
import app.tandemforactual.ui.generated.resources.insights_year_review_income
import app.tandemforactual.ui.generated.resources.insights_year_review_income_detail
import app.tandemforactual.ui.generated.resources.insights_year_review_investment_history_note
import app.tandemforactual.ui.generated.resources.insights_year_review_left_after_spending
import app.tandemforactual.ui.generated.resources.insights_year_review_monthly_spending
import app.tandemforactual.ui.generated.resources.insights_year_review_most_expensive_day
import app.tandemforactual.ui.generated.resources.insights_year_review_net_worth
import app.tandemforactual.ui.generated.resources.insights_year_review_net_worth_fell
import app.tandemforactual.ui.generated.resources.insights_year_review_net_worth_rose
import app.tandemforactual.ui.generated.resources.insights_year_review_net_worth_steady
import app.tandemforactual.ui.generated.resources.insights_year_review_no_payees
import app.tandemforactual.ui.generated.resources.insights_year_review_note
import app.tandemforactual.ui.generated.resources.insights_year_review_over_income
import app.tandemforactual.ui.generated.resources.insights_year_review_payments
import app.tandemforactual.ui.generated.resources.insights_year_review_retirement_accounts
import app.tandemforactual.ui.generated.resources.insights_year_review_retirement_profiles
import app.tandemforactual.ui.generated.resources.insights_year_review_same_period
import app.tandemforactual.ui.generated.resources.insights_year_review_savings_goal_progress
import app.tandemforactual.ui.generated.resources.insights_year_review_savings_rate
import app.tandemforactual.ui.generated.resources.insights_year_review_show_all_years
import app.tandemforactual.ui.generated.resources.insights_year_review_show_recent_years
import app.tandemforactual.ui.generated.resources.insights_year_review_snapshot_today
import app.tandemforactual.ui.generated.resources.insights_year_review_spending
import app.tandemforactual.ui.generated.resources.insights_year_review_spending_about_same
import app.tandemforactual.ui.generated.resources.insights_year_review_spending_detail
import app.tandemforactual.ui.generated.resources.insights_year_review_spending_less
import app.tandemforactual.ui.generated.resources.insights_year_review_spending_more
import app.tandemforactual.ui.generated.resources.insights_year_review_tandem_snapshot
import app.tandemforactual.ui.generated.resources.insights_year_review_through_date
import app.tandemforactual.ui.generated.resources.insights_year_review_title
import app.tandemforactual.ui.generated.resources.insights_year_review_unlocking_soon
import app.tandemforactual.ui.generated.resources.insights_year_review_waiting_detail
import app.tandemforactual.ui.generated.resources.insights_year_review_waiting_title
import app.tandemforactual.ui.generated.resources.insights_year_review_wealth_accounts
import app.tandemforactual.ui.generated.resources.insights_year_review_year
import app.tandemforactual.ui.generated.resources.insights_year_review_year_over_year
import app.tandemforactual.ui.generated.resources.insights_year_review_year_subtitle
import app.tandemforactual.ui.generated.resources.insights_year_review_zero
import app.tandemforactual.ui.generated.resources.loading_content_failed
import app.tandemforactual.ui.generated.resources.planning_debt_months
import com.composables.icons.lucide.ArrowUpRight
import kotlin.math.abs
import kotlinx.coroutines.flow.flowOf
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun YearReviewScreen(
    state: AppState,
    navigation: AppNavigation,
    mobileSession: TandemMobileSession,
    liveAccounts: List<LiveAccountSummary>,
    liveBudgetMonth: LiveBudgetMonthSummary?,
) {
    val today = platformTodayIsoDate()
    val currentYear = today.take(4).toInt()
    val currentYearAvailable = today >= "$currentYear-12-01"
    val daysUntilUnlock = daysUntilDecemberFirst(today)
    val availableYears =
        remember(mobileSession.budgetMonthIds, currentYear, currentYearAvailable) {
            availableReviewYears(mobileSession.budgetMonthIds, currentYear, currentYearAvailable)
        }
    if (availableYears.isEmpty()) {
        YearReviewWaiting(currentYear, daysUntilUnlock)
        return
    }
    YearReviewLoadedScreen(
        state,
        navigation,
        mobileSession,
        liveAccounts,
        liveBudgetMonth,
        today,
        currentYear,
        currentYearAvailable,
        daysUntilUnlock,
        availableYears,
    )
}

@Composable
private fun YearReviewWaiting(
    currentYear: Int,
    daysUntilUnlock: Int,
) {
    PageColumn(verticalSpacing = TandemSpacing.large) {
        YearReviewHeading()
        EmptyStateCard(
            stringResource(Res.string.insights_year_review_waiting_title, currentYear),
            pluralStringResource(
                Res.plurals.insights_year_review_waiting_detail,
                daysUntilUnlock,
                daysUntilUnlock,
                currentYear,
            ),
        )
    }
}

@Composable
private fun YearReviewLoadedScreen(
    state: AppState,
    navigation: AppNavigation,
    mobileSession: TandemMobileSession,
    liveAccounts: List<LiveAccountSummary>,
    liveBudgetMonth: LiveBudgetMonthSummary?,
    today: String,
    currentYear: Int,
    currentYearAvailable: Boolean,
    daysUntilUnlock: Int,
    availableYears: List<Int>,
) {
    var selectedYear by rememberSaveable(state.selectedBudgetId) { mutableIntStateOf(availableYears.firstOrNull() ?: currentYear) }
    var showingAllYears by rememberSaveable(state.selectedBudgetId) { mutableIntStateOf(0) }
    var sawCurrentYearUnlock by rememberSaveable(state.selectedBudgetId, currentYear) { mutableStateOf(currentYearAvailable) }
    androidx.compose.runtime.LaunchedEffect(availableYears, currentYearAvailable) {
        if (currentYearAvailable && !sawCurrentYearUnlock) {
            selectedYear = currentYear
            sawCurrentYearUnlock = true
        }
        if (selectedYear !in availableYears) selectedYear = availableYears.firstOrNull() ?: currentYear
    }
    val counting = rememberAppCounting(state, mobileSession)
    val names = mobileSession.rememberRecordNames()
    val (load, retry) = produceLoadState(counting, selectedYear, today, names) { it.yearReviewFigures(selectedYear, today, names) }
    PageColumn(verticalSpacing = TandemSpacing.large) {
        YearReviewHeader(
            availableYears,
            selectedYear,
            showingAllYears == 1,
            currentYear,
            currentYearAvailable,
            daysUntilUnlock,
            { selectedYear = it },
        ) {
            showingAllYears = if (showingAllYears == 1) 0 else 1
        }
        LoadingContent(
            load.value,
            loading = { SkeletonRows(count = 4) },
            error = { ErrorState(stringResource(Res.string.loading_content_failed), retry) },
        ) { report ->
            YearReviewFiguresContent(state, navigation, mobileSession, liveAccounts, liveBudgetMonth, currentYear, report)
        }
    }
}

@Composable
private fun YearReviewHeader(
    availableYears: List<Int>,
    selectedYear: Int,
    showingAllYears: Boolean,
    currentYear: Int,
    currentYearAvailable: Boolean,
    daysUntilUnlock: Int,
    onSelected: (Int) -> Unit,
    onToggle: () -> Unit,
) {
    YearReviewHeading()
    if (!currentYearAvailable) {
        InlineMessage(
            pluralStringResource(
                Res.plurals.insights_year_review_unlocking_soon,
                daysUntilUnlock,
                currentYear,
                daysUntilUnlock,
            ),
            InlineMessageKind.INFO,
        )
    }
    YearReviewYearPicker(availableYears, selectedYear, showingAllYears, onSelected, onToggle)
}

@Composable
private fun YearReviewFiguresContent(
    state: AppState,
    navigation: AppNavigation,
    mobileSession: TandemMobileSession,
    liveAccounts: List<LiveAccountSummary>,
    liveBudgetMonth: LiveBudgetMonthSummary?,
    currentYear: Int,
    report: YearReviewFigures,
) {
    if (!report.hasCountedActivity) {
        EmptyStateCard(
            stringResource(Res.string.insights_year_review_empty, report.year),
            stringResource(Res.string.insights_year_review_empty_detail),
        )
    } else {
        YearReviewHero(state, report)
        YearReviewTotals(state, report)
        YearReviewMonthly(state, report)
        YearReviewNetWorth(state, report)
        YearReviewAccountClasses(state, report)
        if (report.categories.isNotEmpty()) YearReviewBreakdown(state, report)
        YearReviewHighlights(state, report)
        InlineMessage(stringResource(Res.string.insights_year_review_note), InlineMessageKind.INFO)
    }
    MissingRatesMessage(report.missingRateCurrencies.sorted())
    YearReviewTandemSnapshot(state, mobileSession, liveAccounts, liveBudgetMonth)
    mobileSession.planning.retirementProfiles.takeIf { it.isNotEmpty() }?.let { profiles ->
        InlineMessage(stringResource(Res.string.insights_year_review_snapshot_today), InlineMessageKind.INFO)
        RetirementGlance(state, mobileSession, liveAccounts, profiles, currentYear) { navigation.open(AppRoute.RETIREMENT_SETUP) }
    }
}

@Composable
private fun YearReviewHeading() {
    Column(verticalArrangement = Arrangement.spacedBy(TandemSpacing.extraSmall)) {
        Text(
            stringResource(Res.string.insights_year_review_title),
            color = tandemPalette.text,
            fontSize = TandemTypography.pageTitle,
            fontWeight = FontWeight.SemiBold,
        )
        Text(stringResource(Res.string.insights_year_review_year_subtitle), color = tandemPalette.muted, fontSize = TandemTypography.body)
    }
}

@Composable
private fun YearReviewYearPicker(
    years: List<Int>,
    selectedYear: Int,
    showAll: Boolean,
    onSelected: (Int) -> Unit,
    onToggle: () -> Unit,
) {
    val recent = years.take(RECENT_YEAR_PICKER_COUNT)
    val visibleYears =
        when {
            showAll -> years
            selectedYear in recent -> recent
            else -> (recent.take(RECENT_YEAR_PICKER_COUNT - 1) + selectedYear).distinct().sortedDescending()
        }
    WrappingFilterPills(visibleYears.map { it to it.toString() }, selectedYear, onSelected)
    if (years.size > RECENT_YEAR_PICKER_COUNT) {
        val label =
            if (showAll) {
                stringResource(Res.string.insights_year_review_show_recent_years)
            } else {
                stringResource(Res.string.insights_year_review_show_all_years, years.size)
            }
        TandemActionButton(
            label,
            TandemActionButtonTone.NEUTRAL,
            onClick = onToggle,
        )
    }
}

private const val RECENT_YEAR_PICKER_COUNT = 5
