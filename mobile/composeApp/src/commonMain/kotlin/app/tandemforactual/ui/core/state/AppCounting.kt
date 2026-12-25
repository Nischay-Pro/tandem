package app.tandemforactual.ui.core.state

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.neverEqualPolicy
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
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.countingSources
import app.tandemforactual.data.store.findCountedTransactions
import app.tandemforactual.ui.core.format.budgetCurrencyCode
import app.tandemforactual.ui.core.format.rememberTodayIsoDate
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.budget.accountRecordsWithQueuedEdits
import app.tandemforactual.ui.core.session.budget.waitingEditsFor
import app.tandemforactual.ui.core.session.expectedResult
import app.tandemforactual.ui.core.session.observeCountedRows
import kotlin.concurrent.atomics.AtomicBoolean
import kotlin.concurrent.atomics.AtomicInt
import kotlin.concurrent.atomics.ExperimentalAtomicApi
import kotlin.concurrent.atomics.incrementAndFetch
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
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

/** Where counting gets the transactions: a list already loaded, or the stored budget read one row at a time as it builds. */
internal sealed interface CountingRows {
    class Held(
        val rows: List<SearchableBudgetTransaction>,
    ) : CountingRows

    /**
     * The stored rows at [version]; a new version means they changed and counting reads them again. [isCurrent] turns
     * false once [repository] is no longer the one in use, which ends a read in progress quietly.
     */
    class Stored(
        val repository: LocalBudgetRepository,
        val version: Int,
        val isCurrent: () -> Boolean = { true },
    ) : CountingRows
}

private fun CountingRows.sameAs(other: CountingRows): Boolean =
    when (this) {
        is CountingRows.Held -> other is CountingRows.Held && rows === other.rows
        is CountingRows.Stored -> other is CountingRows.Stored && repository === other.repository && version == other.version
    }

/** Everything the open budget's counting is built from, and the day its balances are for. */
internal class CountingInputs(
    val budgetId: String,
    val rows: CountingRows,
    val records: CountingRecordSet,
    val accountCurrencies: Map<String, String>,
    val budgetCurrency: String,
    val rates: List<ExchangeRate>,
    val monthStart: MonthStart,
    val today: String,
    val setup: CountingSetup = ACTUAL_COUNTING,
    val deletes: WaitingEdits = WaitingEdits(),
) {
    constructor(
        budgetId: String,
        rows: List<SearchableBudgetTransaction>,
        records: CountingRecordSet,
        accountCurrencies: Map<String, String>,
        budgetCurrency: String,
        rates: List<ExchangeRate>,
        monthStart: MonthStart,
        today: String,
        setup: CountingSetup = ACTUAL_COUNTING,
        deletes: WaitingEdits = WaitingEdits(),
    ) : this(budgetId, CountingRows.Held(rows), records, accountCurrencies, budgetCurrency, rates, monthStart, today, setup, deletes)

    /** Whether [other] is built from the very same loaded lists, by identity; accounts, derived per screen, compare by value. */
    fun sameAs(other: CountingInputs?): Boolean =
        other != null &&
            budgetId == other.budgetId &&
            rows.sameAs(other.rows) &&
            records.sameAs(other.records) &&
            accountCurrencies === other.accountCurrencies &&
            rates === other.rates &&
            budgetCurrency == other.budgetCurrency &&
            monthStart == other.monthStart &&
            today == other.today &&
            setup == other.setup &&
            deletes == other.deletes

    /** The counting, or null when stored rows were being read and their repository stopped being the one in use. */
    suspend fun build(): BuiltCounting? {
        val counting =
            when (rows) {
                is CountingRows.Held -> {
                    appCounting(rows.rows, records, accountCurrencies, budgetCurrency, rates, monthStart, setup, deletes)
                }

                is CountingRows.Stored -> {
                    val repository = rows.repository
                    storedAppCounting(
                        repository,
                        budgetId,
                        records,
                        accountCurrencies,
                        budgetCurrency,
                        rates,
                        monthStart,
                        setup,
                        deletes,
                        rows.isCurrent,
                    ) ?: return null
                }
            }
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
 * sync; switching budgets or the display currency drops it. One build runs at a time and a finished build always lands, so a
 * sync that keeps changing the rows still shows each counting as it completes; changes made meanwhile wait as one newest
 * build. All state lives in one worker, started by the first load, that takes its messages in order; [clear] cancels the running build and makes any
 * result of it unwelcome, and a failed build is tried again only for new inputs or [retry]. However a build ends, cancelled from outside or by an unexpected
 * exception included, it reports to the worker, so the next build can start and the screens show the failure.
 */
@OptIn(ExperimentalAtomicApi::class)
internal class AppCountingHolder(
    private val scope: CoroutineScope,
    private val build: suspend (CountingInputs) -> BuiltCounting? = { it.build() },
) {
    private sealed interface Message {
        class Load(
            val inputs: CountingInputs,
        ) : Message

        data object Clear : Message

        data object Retry : Message

        class Done(
            val epoch: Int,
            val stamp: Int,
            val inputs: CountingInputs,
            val result: Result<BuiltCounting?>,
        ) : Message
    }

    /** A counting with the number of clears there had been when its build started; any clear since makes it unwelcome. */
    private class Landed(
        val stamp: Int,
        val value: BuiltCounting,
    )

    private val messages = Channel<Message>(Channel.UNLIMITED)
    private val clears = AtomicInt(0)
    private val working = AtomicBoolean(false)
    private var built by mutableStateOf<Landed?>(null, neverEqualPolicy())

    /** Why the newest build failed, until its inputs change or [retry] asks again; null while all is well. */
    var failure by mutableStateOf<Exception?>(null)
        private set

    private var wanted: CountingInputs? = null
    private var settled: CountingInputs? = null
    private var running: Job? = null
    private var epoch = 0

    fun valueFor(
        budgetId: String,
        currencyCode: String,
    ): BuiltCounting? =
        built
            ?.takeIf { it.stamp == clears.load() }
            ?.value
            ?.takeIf { it.budgetId == budgetId && it.currencyCode == currencyCode }

    fun load(inputs: CountingInputs) {
        messages.trySend(Message.Load(inputs))
        if (working.compareAndSet(false, true)) {
            scope.launch {
                for (message in messages) handle(message)
            }
        }
    }

    /**
     * Forgets the counting and stops the build in progress, as when a budget is closed or the app signs out. Readers see
     * nothing from before it as soon as it returns, from any thread; the worker then cancels the build.
     */
    fun clear() {
        clears.incrementAndFetch()
        messages.trySend(Message.Clear)
        built = null
    }

    /** Builds the newest inputs again after a failure, for a person who asked. */
    fun retry() {
        messages.trySend(Message.Retry)
    }

    private fun handle(message: Message) {
        when (message) {
            is Message.Load -> if (!message.inputs.sameAs(wanted)) wanted = message.inputs
            Message.Clear -> forget()
            Message.Retry -> if (failure != null) settled = null
            is Message.Done -> if (message.epoch == epoch) land(message.stamp, message.inputs, message.result)
        }
        startNewest()
    }

    private fun forget() {
        epoch++
        running?.cancel()
        running = null
        wanted = null
        settled = null
        built = null
        failure = null
    }

    private fun land(
        stamp: Int,
        inputs: CountingInputs,
        result: Result<BuiltCounting?>,
    ) {
        running = null
        val current = stamp == clears.load()
        settled = inputs.takeIf { current }
        result.fold(
            { value ->
                failure = null
                if (value != null && current) built = Landed(stamp, value)
            },
            { error -> failure = error as? Exception },
        )
    }

    private fun startNewest() {
        val next = wanted ?: return
        if (running != null || next === settled) return
        val startedIn = epoch
        val stamp = clears.load()
        settled = null
        failure = null
        running =
            scope.launch {
                var result: Result<BuiltCounting?> = Result.failure(IllegalStateException("The counting build ended without a result"))
                try {
                    result = expectedResult { build(next) }
                } finally {
                    messages.trySend(Message.Done(startedIn, stamp, next, result))
                }
            }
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

/**
 * [appCounting] reading the stored transactions of [budgetId] one row at a time, so none are held but the counted ones;
 * null when [isCurrent] turned false meanwhile.
 */
internal suspend fun storedAppCounting(
    repository: LocalBudgetRepository,
    budgetId: String,
    records: CountingRecordSet,
    accountCurrencies: Map<String, String>,
    budgetCurrency: String,
    rates: List<ExchangeRate>,
    monthStart: MonthStart,
    setup: CountingSetup = ACTUAL_COUNTING,
    deletes: WaitingEdits = WaitingEdits(),
    isCurrent: () -> Boolean = { true },
): AppCounting? {
    val sources = records.sources()
    val transactions = repository.findCountedTransactions(budgetId, sources.payees, isCurrent) ?: return null
    val classes = setup.accountClasses(records.accounts)
    val currencies = accountCurrencies.filterValues { it != budgetCurrency }
    return AppCounting(
        deletes.book(countingBook(sources, classes, currencies, transactions)),
        CountingCurrency(budgetCurrency, rates),
        setup.options,
        monthStart,
        deletes,
    )
}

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
    LaunchedEffect(budgetId, mobileSession.databaseGeneration) {
        if (budgetId.isNotBlank()) mobileSession.observeCountedRows(budgetId)
    }
    val repository = mobileSession.repository
    if (repository == null || mobileSession.countedRowsBudgetId != budgetId) return null
    val rows =
        CountingRows.Stored(repository, mobileSession.countedRowsVersion) {
            mobileSession.repository === repository && mobileSession.countedRowsBudgetId == budgetId
        }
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
