package app.tandemforactual.ui.core.state

import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.structuralEqualityPolicy
import app.tandemforactual.data.counting.CountedBalances
import app.tandemforactual.data.counting.CountedFlows
import app.tandemforactual.data.counting.CountedForecastStart
import app.tandemforactual.data.counting.CountedMoney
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
import app.tandemforactual.data.queued.WaitingActivity
import app.tandemforactual.data.queued.WaitingEdits
import app.tandemforactual.data.store.countingSources
import app.tandemforactual.ui.core.format.budgetCurrencyCode
import app.tandemforactual.ui.core.format.rememberTodayIsoDate
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.budget.accountRecordsWithQueuedEdits
import app.tandemforactual.ui.core.session.budget.waitingEditsFor
import app.tandemforactual.ui.core.session.expectedResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch

/**
 * The open budget as the counting module reads it, with the one converter and the counting choices every total uses.
 * [deletes] are the deletes waiting to sync, which [book] already reads as synced.
 */
internal data class AppCounting(
    val book: CountingBook,
    val currency: CountingCurrency,
    val options: CountingOptions,
    val monthStart: MonthStart,
    val deletes: WaitingEdits = WaitingEdits(),
) {
    fun window(
        monthId: String,
        today: String,
    ): CountingWindow = countingWindow(monthId, monthStart, today)

    fun flows(window: CountingWindow): CountedFlows = Counting.flows(book, window, currency, options)

    fun rows(window: CountingWindow): CountedRows = Counting.rows(book, window, currency, options)

    /** Every row whatever its date, as Actual's account list counts balances. */
    fun balances(today: String): CountedBalances = Counting.balances(book, today, currency, options)

    /** What a forecast from [today] starts from, as Actual's forecast counts it. */
    fun forecastStart(today: String): CountedForecastStart = Counting.forecastStart(book, today, currency, options)
}

/** The budget's records as plain JSON, each with its id, for [countingBook]. */
internal class CountingRecordSet(
    val categories: List<BudgetRecordEntity>,
    val groups: List<BudgetRecordEntity>,
    val payees: List<BudgetRecordEntity>,
    val accounts: List<BudgetRecordEntity>,
) {
    fun sources(): CountingSources = countingSources(categories, groups, payees, accounts)
}

/** Everything the open budget's counting is built from, and the day its balances are for. */
internal class CountingInputs(
    val budgetId: String,
    val rows: List<SearchableBudgetTransaction>,
    val records: CountingRecordSet,
    val accountCurrencies: Map<String, String>,
    val budgetCurrency: String,
    val rates: List<ExchangeRate>,
    val monthStart: MonthStart,
    val today: String,
    val setup: CountingSetup = ACTUAL_COUNTING,
    val deletes: WaitingEdits = WaitingEdits(),
) {
    /** Whether [other] is built from the very same loaded lists, by identity; accounts, derived per screen, compare by value. */
    fun sameAs(other: CountingInputs?): Boolean =
        other != null &&
            budgetId == other.budgetId &&
            rows === other.rows &&
            records.sameAs(other.records) &&
            accountCurrencies === other.accountCurrencies &&
            rates === other.rates &&
            budgetCurrency == other.budgetCurrency &&
            monthStart == other.monthStart &&
            today == other.today &&
            setup == other.setup &&
            deletes == other.deletes

    fun build(): BuiltCounting {
        val counting = appCounting(rows, records, accountCurrencies, budgetCurrency, rates, monthStart, setup, deletes)
        return BuiltCounting(budgetId, budgetCurrency, counting, today, counting.balances(today), counting.forecastStart(today))
    }
}

/** A budget's counting, its balances today as Actual shows them, and where a forecast from today starts. */
internal class BuiltCounting(
    val budgetId: String,
    val currencyCode: String,
    val counting: AppCounting,
    val today: String,
    val todayBalances: CountedBalances,
    val forecastStart: CountedForecastStart,
) {
    /** [accountIds]' balances today, added up in the budget's currency. */
    fun accountsTotal(accountIds: Collection<String>): CountedMoney =
        Counting.accountsTotal(counting.book, todayBalances, accountIds, today, counting.currency)

    /** An account group's total from its rows' [balances], each split by its own total as Actual's group balance counts it. */
    fun groupTotal(balances: Map<String, Long>): CountedMoney =
        Counting.accountsTotal(counting.book, todayBalances.copy(byAccount = balances), balances.keys, today, counting.currency)
}

private fun CountingRecordSet.sameAs(other: CountingRecordSet): Boolean =
    categories === other.categories && groups === other.groups && payees === other.payees && accounts == other.accounts

/**
 * The one counting for the open budget, built once per change of its data off the main thread and shared by every
 * screen that counts. While a rebuild for the same budget runs, the last one stays, so nothing blinks after a save or
 * sync; switching budgets or the display currency drops it. One build runs at a time and a finished build always lands, so a sync that
 * keeps changing the rows still shows each counting as it completes; changes made meanwhile wait as one newest build.
 */
internal class AppCountingHolder(
    scope: CoroutineScope,
    private val build: (CountingInputs) -> BuiltCounting = CountingInputs::build,
) {
    private val waiting = Channel<CountingInputs>(Channel.CONFLATED)
    private var building: CountingInputs? = null
    private var cleared = 0
    private var built by mutableStateOf<BuiltCounting?>(null)

    init {
        scope.launch {
            for (inputs in waiting) {
                val epoch = cleared
                expectedResult { build(inputs) }.fold({ if (cleared == epoch) built = it }, { if (building === inputs) building = null })
            }
        }
    }

    fun valueFor(
        budgetId: String,
        currencyCode: String,
    ): BuiltCounting? = built?.takeIf { it.budgetId == budgetId && it.currencyCode == currencyCode }

    fun load(inputs: CountingInputs) {
        if (inputs.sameAs(building)) return
        building = inputs
        waiting.trySend(inputs)
    }

    /** Forgets the counting and any build still waiting, as when a budget is closed or the app signs out. */
    fun clear() {
        cleared++
        building = null
        built = null
        waiting.tryReceive()
    }
}

/**
 * [rows] and the budget's records read for counting, in [budgetCurrency] with [rates], under the budget's [setup], as
 * they stand once the waiting [deletes] sync.
 */
internal fun appCounting(
    rows: List<SearchableBudgetTransaction>,
    records: CountingRecordSet,
    accountCurrencies: Map<String, String>,
    budgetCurrency: String,
    rates: List<ExchangeRate>,
    monthStart: MonthStart,
    setup: CountingSetup = ACTUAL_COUNTING,
    deletes: WaitingEdits = WaitingEdits(),
): AppCounting =
    AppCounting(
        deletes.book(
            countingBook(
                rows,
                records.sources(),
                setup.accountClasses(records.accounts),
                accountCurrencies.filterValues { it != budgetCurrency },
            ),
        ),
        CountingCurrency(budgetCurrency, rates),
        setup.options,
        monthStart,
        deletes,
    )

/** The open budget's shared counting and today's balances, or null until its transactions have loaded and it has been built. */
@Composable
internal fun rememberBuiltCounting(
    state: AppState,
    mobileSession: TandemMobileSession,
): BuiltCounting? {
    val budgetId = state.selectedBudgetId
    val holder = mobileSession.counting
    val today = rememberTodayIsoDate()
    val accounts =
        remember(mobileSession, budgetId) {
            derivedStateOf(structuralEqualityPolicy()) {
                mobileSession.budgetQueue.accountRecordsWithQueuedEdits(budgetId, mobileSession.accountRecords)
            }
        }.value
    val deletes = rememberWaitingDeletes(budgetId, mobileSession)
    val rows = rememberBudgetTransactions(state, mobileSession) ?: return holder.valueFor(budgetId, state.budgetCurrencyCode)
    val inputs =
        CountingInputs(
            budgetId,
            rows,
            CountingRecordSet(
                mobileSession.categoryRecords,
                mobileSession.categoryGroupRecords,
                mobileSession.payeeRecords,
                accounts,
            ),
            mobileSession.planning.accountCurrencies,
            state.budgetCurrencyCode,
            mobileSession.planning.exchangeRates,
            state.monthStart,
            today,
            mobileSession.planning.countingSetup(),
            deletes,
        )
    SideEffect { holder.load(inputs) }
    return holder.valueFor(budgetId, state.budgetCurrencyCode)
}

/** The open budget's shared counting, or null until its transactions have loaded and it has been built. */
@Composable
internal fun rememberAppCounting(
    state: AppState,
    mobileSession: TandemMobileSession,
): AppCounting? = rememberBuiltCounting(state, mobileSession)?.counting

/** [budgetId]'s budget edits and transaction changes waiting to sync, read as counting and the budget screen read them. */
internal fun TandemMobileSession.waitingEditsFor(budgetId: String): WaitingEdits =
    budgetQueue.waitingEditsFor(budgetId, categoryRecords).copy(activity = waitingActivityFor(budgetId))

/** What [budgetId]'s transaction changes waiting to sync add to its months, or nothing for a budget not open. */
internal fun TandemMobileSession.waitingActivityFor(budgetId: String): WaitingActivity =
    if (waitingActivityBudgetId == budgetId) waitingActivity else WaitingActivity()

/** [waitingEditsFor] kept current as the queue and the budget's categories change. */
@Composable
internal fun rememberWaitingEdits(
    budgetId: String,
    mobileSession: TandemMobileSession,
): WaitingEdits =
    remember(mobileSession, budgetId) {
        derivedStateOf(structuralEqualityPolicy()) { mobileSession.waitingEditsFor(budgetId) }
    }.value

/** The deletes among [rememberWaitingEdits], which change only when a delete is queued, sent or undone. */
@Composable
internal fun rememberWaitingDeletes(
    budgetId: String,
    mobileSession: TandemMobileSession,
): WaitingEdits {
    val waiting = rememberWaitingEdits(budgetId, mobileSession)
    return remember(waiting) { waiting.deletes() }
}
