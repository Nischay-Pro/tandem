package app.tandemforactual.ui.core.format

import app.tandemforactual.data.database.SearchableBudgetTransaction
import app.tandemforactual.data.planning.ConvertedTotal
import app.tandemforactual.data.planning.ExchangeRate
import app.tandemforactual.data.planning.convertMinor
import app.tandemforactual.data.planning.convertedTotal
import app.tandemforactual.data.planning.rateBetween
import app.tandemforactual.ui.core.DATE_LENGTH
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveAccountSummary

/** Turns account balances into the budget's currency with the rates the person entered. */
internal data class BudgetCurrencyConverter(
    val accountCurrencies: Map<String, String>,
    val budgetCurrency: String,
    val rates: List<ExchangeRate>,
) {
    /** The amount in the budget's currency, or null when the account's currency has no rate. [onOrBefore] picks a past rate. */
    fun convert(
        accountId: String,
        amountMinor: Long,
        onOrBefore: String? = null,
    ): Long? {
        val currency = accountCurrencies[accountId]?.takeIf { it != budgetCurrency } ?: return amountMinor
        return rateBetween(currency, budgetCurrency, rates, onOrBefore)?.let { convertMinor(amountMinor, it) }
    }

    /** [accounts] with balances in the budget's currency, leaving out those whose currency has no rate. */
    fun inBudgetCurrency(accounts: List<LiveAccountSummary>): List<LiveAccountSummary> =
        accounts.mapNotNull { account ->
            val balance = account.balanceMinor ?: return@mapNotNull account
            convert(account.id, balance)?.let { account.copy(balanceMinor = it) }
        }

    /** The currencies of [accounts] that have no rate to the budget's currency. */
    fun missingRates(accounts: List<LiveAccountSummary>): List<String> =
        accounts
            .mapNotNull { accountCurrencies[it.id] }
            .filter { it != budgetCurrency && rateBetween(it, budgetCurrency, rates) == null }
            .distinct()
            .sorted()

    /** [transactions] in the budget's currency at each one's date, leaving out those whose currency has no rate. */
    fun transactionsInBudgetCurrency(transactions: List<SearchableBudgetTransaction>): List<SearchableBudgetTransaction> {
        if (accountCurrencies.values.all { it == budgetCurrency }) return transactions
        return transactions.mapNotNull { tx ->
            val account = tx.accountId ?: return@mapNotNull tx
            val amount = tx.amountMinor ?: return@mapNotNull tx
            convert(account, amount, tx.recordDate?.take(DATE_LENGTH))?.let { tx.copy(amountMinor = it) }
        }
    }

    fun total(accounts: List<Pair<String, Long?>>): ConvertedTotal =
        convertedTotal(accounts.map { (id, balance) -> (balance ?: 0L) to accountCurrencies[id] }, budgetCurrency, rates)
}

internal fun TandemMobileSession.budgetCurrencyConverter(state: AppState): BudgetCurrencyConverter =
    BudgetCurrencyConverter(planning.accountCurrencies, state.budgetCurrencyCode, planning.exchangeRates)
