package app.tandemforactual.ui.feature.retirement

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import app.tandemforactual.data.planning.RetirementCurrencies
import app.tandemforactual.data.planning.RetirementIncome
import app.tandemforactual.data.planning.RetirementProfile
import app.tandemforactual.data.planning.convertMinor
import app.tandemforactual.data.planning.rateBetween
import app.tandemforactual.data.regions.global.pension.PublicPensions
import app.tandemforactual.ui.core.MONTHS_PER_YEAR
import app.tandemforactual.ui.core.format.budgetCurrencyConverter
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveAccountSummary

/** Savings in the budget's currency, pensions as yearly income, and the currencies that had no rate to convert them. */
internal class OutlookMoney(
    val savingsMinor: Long,
    val incomes: List<RetirementIncome>,
    val missingRates: List<String>,
)

@Composable
internal fun rememberOutlookMoney(
    state: AppState,
    mobileSession: TandemMobileSession,
    liveAccounts: List<LiveAccountSummary>,
    profiles: List<RetirementProfile>,
): OutlookMoney {
    val converter = mobileSession.budgetCurrencyConverter(state)
    val pensions = mobileSession.planning.pensionIncomes
    return remember(liveAccounts, profiles, converter, pensions) {
        val balances = liveAccounts.associate { it.id to (it.balanceMinor ?: 0L) }
        val balance =
            RetirementCurrencies.balanceIn(
                converter.budgetCurrency,
                profiles,
                balances,
                converter.budgetCurrency,
                converter.accountCurrencies,
                converter.rates,
            )
        val missing = balance.missingRates.toMutableSet()
        val incomes =
            pensions.mapNotNull { estimate ->
                val currency = PublicPensions.byId(estimate.pensionId)?.currencyIn(converter.budgetCurrency) ?: return@mapNotNull null
                val monthly =
                    if (currency == converter.budgetCurrency) {
                        estimate.monthlyMinor
                    } else {
                        rateBetween(currency, converter.budgetCurrency, converter.rates)?.let { convertMinor(estimate.monthlyMinor, it) }
                    }
                if (monthly == null) missing += currency
                monthly?.let { RetirementIncome(estimate.startAge, it * MONTHS_PER_YEAR) }
            }
        OutlookMoney(balance.totalMinor, incomes, missing.sorted())
    }
}
