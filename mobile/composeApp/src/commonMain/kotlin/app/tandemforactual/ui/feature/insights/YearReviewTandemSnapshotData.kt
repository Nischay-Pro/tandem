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
import app.tandemforactual.ui.core.planning.debtPayoffExtra
import app.tandemforactual.ui.core.planning.debtPayoffExtraSteps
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

internal fun buildYearReviewTandemSnapshot(
    state: AppState,
    mobileSession: TandemMobileSession,
    liveAccounts: List<LiveAccountSummary>,
    liveBudgetMonth: LiveBudgetMonthSummary?,
    cryptoHoldings: List<app.tandemforactual.data.planning.CryptoHolding>,
): YearReviewTandemSnapshot {
    val goals = mobileSession.planning.savingsGoals
    val converter = mobileSession.budgetCurrencyConverter(state)
    val completedGoals =
        goals.count { goal ->
            val saved = goalProgressSaved(goal, liveBudgetMonth, liveAccounts, converter)
            val target =
                HoldingsMath.convertBetween(
                    goal.targetMinor,
                    goal.currency,
                    state.budgetCurrencyCode,
                    state.budgetCurrencyCode,
                    mobileSession.planning.exchangeRates,
                )
            saved != null && target != null && saved >= target
        }
    val debt = debtPayoffSnapshot(state, mobileSession, liveAccounts, converter)
    val investmentHoldings = mobileSession.planning.holdings
    val investmentTotal =
        investmentHoldingsTotal(
            investmentHoldings,
            mobileSession.planning.accountCurrencies,
            state.budgetCurrencyCode,
            mobileSession.planning.exchangeRates,
        )
    val cryptoValues =
        cryptoHoldings.map {
            CryptoMath.value(it, state.cryptoPricesEnabled, state.budgetCurrencyCode, mobileSession.planning.exchangeRates)
        }
    return YearReviewTandemSnapshot(
        goals.size,
        completedGoals,
        debt.accounts,
        debt.readyAccounts,
        debt.payoffMonths,
        mobileSession.planning.retirementProfiles.size,
        investmentHoldings.size,
        investmentTotal,
        cryptoHoldings.size,
        completeCryptoHoldingsTotal(cryptoValues, state.budgetCurrencyCode),
    )
}

internal fun completeCryptoHoldingsTotal(
    values: List<app.tandemforactual.data.planning.CryptoValue>,
    budgetCurrency: String,
): Long? =
    values
        .takeIf { holdings -> holdings.isNotEmpty() && holdings.all { it.currency == budgetCurrency && it.valueMinor != null } }
        ?.sumOf { it.valueMinor ?: 0L }

private data class YearReviewDebtSnapshot(
    val accounts: Int,
    val readyAccounts: Int,
    val payoffMonths: Int?,
)

private fun debtPayoffSnapshot(
    state: AppState,
    mobileSession: TandemMobileSession,
    liveAccounts: List<LiveAccountSummary>,
    converter: app.tandemforactual.ui.core.format.BudgetCurrencyConverter,
): YearReviewDebtSnapshot {
    val terms = mobileSession.planning.debtTerms
    val debts =
        liveAccounts.filter { account ->
            val debtTerms = terms.firstOrNull { it.accountId == account.id }
            !account.closed && (account.balanceMinor ?: 0L) < 0L && debtTerms?.kind != DebtKind.NOT_DEBT && debtTerms?.paysInFull != true
        }
    val ready = debts.mapNotNull { debtInput(it, terms, converter) }
    val minimumTotal = ready.sumOf(DebtInput::minimumMinor)
    val extra = debtPayoffExtra(state.planningInputs.debtExtraMinor, debtPayoffExtraSteps(minimumTotal))
    val plan = PlanningMath.plan(ready, extra, state.planningInputs.debtStrategy)
    return YearReviewDebtSnapshot(debts.size, ready.size, plan?.months.takeIf { ready.size == debts.size })
}

private fun debtInput(
    account: LiveAccountSummary,
    terms: List<app.tandemforactual.data.planning.DebtTerms>,
    converter: app.tandemforactual.ui.core.format.BudgetCurrencyConverter,
): DebtInput? {
    val debt = terms.firstOrNull { it.accountId == account.id } ?: return null
    val apr = debt.aprBasisPoints ?: return null
    val balance = account.balanceMinor?.let { converter.convert(account.id, it) } ?: return null
    if (balance >= 0L) return null
    val minimum = debt.minimumPaymentMinor?.let { converter.convert(account.id, it) } ?: return null
    return DebtInput(account.id, -balance, apr, minimum)
}

private fun investmentHoldingsTotal(
    holdings: List<Holding>,
    accountCurrencies: Map<String, String>,
    budgetCurrency: String,
    rates: List<app.tandemforactual.data.planning.ExchangeRate>,
): Long? {
    if (holdings.isEmpty()) return null
    val totals =
        holdings.groupBy(Holding::accountId).mapNotNull { (accountId, accountHoldings) ->
            val accountCurrency = accountCurrencies[accountId] ?: budgetCurrency
            val summary = HoldingsMath.summary(accountHoldings, accountCurrency, budgetCurrency, rates)
            if (summary.missingRates.isNotEmpty()) return@mapNotNull null
            HoldingsMath.convertBetween(summary.totalMinor, accountCurrency, budgetCurrency, budgetCurrency, rates)
        }
    return totals.takeIf { it.size == holdings.map(Holding::accountId).distinct().size }?.sum()
}

private fun goalProgressSaved(
    goal: app.tandemforactual.data.planning.SavingsGoal,
    month: LiveBudgetMonthSummary?,
    accounts: List<LiveAccountSummary>,
    converter: app.tandemforactual.ui.core.format.BudgetCurrencyConverter,
): Long? {
    val categoryBalance =
        goal.categoryId?.let { id ->
            month
                ?.groups
                ?.flatMap { it.categories }
                ?.firstOrNull { it.id == id }
                ?.balanceMinor
        }
    val accountBalance =
        goal.accountId?.let { id ->
            accounts.firstOrNull { it.id == id }?.balanceMinor?.let { converter.convert(id, it) }
        }
    return (categoryBalance ?: accountBalance)?.coerceAtLeast(0L)
}
