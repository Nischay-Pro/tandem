package app.tandemforactual.ui.core.state

import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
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
import app.tandemforactual.ui.core.format.platformTodayIsoDate
import app.tandemforactual.ui.core.session.TandemMobileSession
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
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

    private var lastBalances: Pair<String, CountedBalances>? = null

    /** Balances at the end of [today], kept for the day so screens reading them again don't count again. */
    fun balances(today: String): CountedBalances =
        lastBalances?.takeIf { it.first == today }?.second
            ?: Counting.balances(book, today, today, currency, options).also { lastBalances = today to it }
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

/** Everything the open budget's counting is built from. */
internal class CountingInputs(
    val rows: List<SearchableBudgetTransaction>,
    val records: CountingRecordSet,
    val accountCurrencies: Map<String, String>,
    val budgetCurrency: String,
    val rates: List<ExchangeRate>,
    val monthStart: MonthStart,
) {
    /** Whether [other] is built from the very same loaded lists, checked by identity so it stays cheap on every frame. */
    fun sameAs(other: CountingInputs?): Boolean =
        other != null &&
            rows === other.rows &&
            records.sameAs(other.records) &&
            accountCurrencies === other.accountCurrencies &&
            rates === other.rates &&
            budgetCurrency == other.budgetCurrency &&
            monthStart == other.monthStart

    fun build(): AppCounting = appCounting(rows, records, accountCurrencies, budgetCurrency, rates, monthStart)
}

private fun CountingRecordSet.sameAs(other: CountingRecordSet): Boolean =
    categories === other.categories && groups === other.groups && payees === other.payees && accounts === other.accounts

/**
 * The one counting for the open budget, built once per change of its data off the main thread and shared by every
 * screen that counts.
 */
internal class AppCountingHolder(
    private val scope: CoroutineScope,
) {
    private var building: CountingInputs? = null
    private var job: Job? = null
    private var built by mutableStateOf<Pair<CountingInputs, AppCounting>?>(null)

    fun valueFor(inputs: CountingInputs): AppCounting? = built?.takeIf { inputs.sameAs(it.first) }?.second

    fun load(inputs: CountingInputs) {
        if (inputs.sameAs(building)) return
        building = inputs
        job?.cancel()
        job =
            scope.launch {
                val counting = inputs.build()
                counting.balances(platformTodayIsoDate())
                ensureActive()
                built = inputs to counting
            }
    }
}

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

/** The open budget's shared counting, or null until its transactions have loaded and it has been built. */
@Composable
internal fun rememberAppCounting(
    state: AppState,
    mobileSession: TandemMobileSession,
): AppCounting? {
    val rows = rememberBudgetTransactions(state, mobileSession) ?: return null
    val inputs =
        CountingInputs(
            rows,
            CountingRecordSet(
                mobileSession.categoryRecords,
                mobileSession.categoryGroupRecords,
                mobileSession.payeeRecords,
                mobileSession.accountRecords,
            ),
            mobileSession.planning.accountCurrencies,
            state.budgetCurrencyCode,
            mobileSession.planning.exchangeRates,
            state.monthStart,
        )
    val holder = mobileSession.counting
    SideEffect { holder.load(inputs) }
    return holder.valueFor(inputs)
}
