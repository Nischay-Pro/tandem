@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.insights

import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import app.tandemforactual.data.planning.CryptoMath
import app.tandemforactual.data.planning.DebtInput
import app.tandemforactual.data.planning.DebtKind
import app.tandemforactual.data.planning.Holding
import app.tandemforactual.data.planning.HoldingsMath
import app.tandemforactual.data.planning.PlanningMath
import app.tandemforactual.data.planning.cryptoHoldings
import app.tandemforactual.ui.core.format.budgetCurrencyCode
import app.tandemforactual.ui.core.format.budgetCurrencyConverter
import app.tandemforactual.ui.core.planning.debtPayoffExtra
import app.tandemforactual.ui.core.planning.debtPayoffExtraSteps
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveAccountSummary
import app.tandemforactual.ui.core.state.LiveBudgetMonthSummary
import app.tandemforactual.ui.core.state.planningInputs

internal fun buildYearReviewTandemSnapshot(
    state: AppState,
    mobileSession: TandemMobileSession,
    liveAccounts: List<LiveAccountSummary>,
    liveBudgetMonth: LiveBudgetMonthSummary?,
    cryptoHoldings: List<app.tandemforactual.data.planning.CryptoHolding>,
): YearReviewTandemSnapshot {
    val goals = mobileSession.planning.savingsGoals
    val converter = mobileSession.budgetCurrencyConverter(state)
    val goalProgress =
        goals.mapNotNull { goal ->
            val saved = goalProgressSaved(goal, liveBudgetMonth, liveAccounts, converter)
            val target =
                HoldingsMath.convertBetween(
                    goal.targetMinor,
                    goal.currency,
                    state.budgetCurrencyCode,
                    state.budgetCurrencyCode,
                    mobileSession.planning.exchangeRates,
                )
            if (saved == null || target == null || target <= 0L) {
                null
            } else {
                (saved.toDouble() / target.toDouble()).toFloat().coerceIn(0f, 1f)
            }
        }
    val completedGoals = goalProgress.count { it >= 1f }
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
        goalProgress,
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
