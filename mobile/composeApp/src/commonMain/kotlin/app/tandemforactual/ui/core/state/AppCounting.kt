package app.tandemforactual.ui.core.state

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import app.tandemforactual.data.counting.CountedBalances
import app.tandemforactual.data.counting.CountedFlows
import app.tandemforactual.data.counting.CountedRows
import app.tandemforactual.data.counting.Counting
import app.tandemforactual.data.counting.CountingBook
import app.tandemforactual.data.counting.CountingCurrency
import app.tandemforactual.data.counting.CountingOptions
import app.tandemforactual.data.counting.CountingSources
import app.tandemforactual.data.counting.CountingWindow
import app.tandemforactual.data.counting.countingBook
import app.tandemforactual.data.counting.countingWindow
import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.data.database.SearchableBudgetTransaction
import app.tandemforactual.data.planning.ExchangeRate
import app.tandemforactual.data.planning.MonthStart
import app.tandemforactual.ui.core.ID_FIELD
import app.tandemforactual.ui.core.format.budgetCurrencyCode
import app.tandemforactual.ui.core.session.TandemMobileSession
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** The open budget as the counting module reads it, with the one converter and the counting choices every total uses. */
internal data class AppCounting(
    val book: CountingBook,
    val currency: CountingCurrency,
    val options: CountingOptions,
    val monthStart: MonthStart,
) {
    fun window(
        monthId: String,
        today: String,
    ): CountingWindow = countingWindow(monthId, monthStart, today)

    fun flows(window: CountingWindow): CountedFlows = Counting.flows(book, window, currency, options)

    fun rows(window: CountingWindow): CountedRows = Counting.rows(book, window, currency, options)

    fun balances(today: String): CountedBalances = Counting.balances(book, today, today, currency, options)
}

/** The budget's records as plain JSON, each with its id, for [countingBook]. */
internal class CountingRecordSet(
    val categories: List<BudgetRecordEntity>,
    val groups: List<BudgetRecordEntity>,
    val payees: List<BudgetRecordEntity>,
    val accounts: List<BudgetRecordEntity>,
) {
    fun sources(): CountingSources = CountingSources(emptyList(), categories.bodies(), groups.bodies(), payees.bodies(), accounts.bodies())
}

private fun List<BudgetRecordEntity>.bodies(): List<JsonObject> =
    map { record -> JsonObject((record.recordBody() ?: JsonObject(emptyMap())) + (ID_FIELD to JsonPrimitive(record.recordId))) }

/** [rows] and the budget's records read for counting, in [budgetCurrency] with [rates]. */
internal fun appCounting(
    rows: List<SearchableBudgetTransaction>,
    records: CountingRecordSet,
    accountCurrencies: Map<String, String>,
    budgetCurrency: String,
    rates: List<ExchangeRate>,
    monthStart: MonthStart,
): AppCounting =
    AppCounting(
        countingBook(rows, records.sources(), emptyMap(), accountCurrencies.filterValues { it != budgetCurrency }),
        CountingCurrency(budgetCurrency, rates),
        CountingOptions(),
        monthStart,
    )

/** The open budget's counting, or null until its transactions have loaded. */
@Composable
internal fun rememberAppCounting(
    state: AppState,
    mobileSession: TandemMobileSession,
): AppCounting? {
    val rows = rememberBudgetTransactions(state, mobileSession)
    val records =
        CountingRecordSet(
            mobileSession.categoryRecords,
            mobileSession.categoryGroupRecords,
            mobileSession.payeeRecords,
            mobileSession.accountRecords,
        )
    val currencies = mobileSession.planning.accountCurrencies
    val rates = mobileSession.planning.exchangeRates
    val budgetCurrency = state.budgetCurrencyCode
    val monthStart = state.monthStart
    return remember(
        rows,
        records.categories,
        records.groups,
        records.payees,
        records.accounts,
        currencies,
        rates,
        budgetCurrency,
        monthStart,
    ) {
        rows?.let { appCounting(it, records, currencies, budgetCurrency, rates, monthStart) }
    }
}
