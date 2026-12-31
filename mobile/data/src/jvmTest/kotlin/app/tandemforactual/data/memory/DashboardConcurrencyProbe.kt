package app.tandemforactual.data.memory

import androidx.room3.Room
import app.tandemforactual.data.actual.ActualRelease
import app.tandemforactual.data.counting.CountingCurrency
import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.data.database.SearchableBudgetTransaction
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.database.openTandemDatabase
import app.tandemforactual.data.queued.WaitingEdits
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.SummaryCurrencies
import app.tandemforactual.data.store.observeRecordChanges
import app.tandemforactual.data.store.observeSearchableTransactions
import app.tandemforactual.data.store.readFormulaBudget
import app.tandemforactual.data.store.summaryCard
import app.tandemforactual.data.store.summaryCardMeta
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject

private const val TODAY = "2026-12-24"
private const val MEGABYTE = 1024 * 1024
private const val BATCH_ROWS = 10
private const val MIN_BATCHES = 12
private const val MAX_BATCHES = 400
private const val WRITE_GAP_MS = 150L
private const val SETTLE_POLLS = 6_000
private const val POLL_MS = 10L
private const val SAMPLE_MS = 20L
private const val POSITIVE = """{"field":"amount","op":"gt","value":0}"""
private const val NEGATIVE = """{"field":"amount","op":"lt","value":0}"""

private fun defaultCards(budget: app.tandemforactual.data.formula.FormulaBudget) {
    val currencies = SummaryCurrencies(CountingCurrency("USD", emptyList()), emptyMap())

    fun card(
        type: String,
        sign: String,
    ): Double? {
        val meta =
            Json.parseToJsonElement(
                """{"timeFrame":{"mode":"yearToDate"},"conditions":[$sign],"content":"{\"type\":\"$type\"}"}""",
            )
        return summaryCard(summaryCardMeta(meta as JsonObject), budget, currencies).value
    }
    check(card("sum", POSITIVE) != null)
    check(card("sum", NEGATIVE) != null)
    check(card("avgPerTransact", NEGATIVE) != null)
    check(card("avgPerMonth", NEGATIVE) != null)
}

private fun newRows(batch: Int) =
    (0 until BATCH_ROWS).map { i ->
        val id = "n$batch-$i"
        BudgetRecordEntity(
            "budget",
            "transaction",
            id,
            """{"id":"$id","account":"checking","date":"2026-12-2${1 + i % 3}","amount":-${2_000 + i},"payee":"p${i % 600}","category":"groceries"}""",
            "r$id",
            null,
            false,
            false,
            "g",
            "2026-12-2${1 + i % 3}",
            "checking",
            "groceries",
            "p${i % 600}",
            -2_000L - i,
            null,
        )
    }

/**
 * The open dashboard of a budget held in the database file named by the argument, as the app has it: the shared
 * transaction list swapped on each change with the previous one still held, and the default cards read again after
 * each settled change, one read at a time. New rows keep arriving until a read has finished.
 */
fun main(args: Array<String>) =
    runBlocking {
        val database =
            openTandemDatabase(Room.databaseBuilder<TandemDatabase>(name = args.first()).setQueryCoroutineContext(Dispatchers.IO))
        try {
            hold(LocalBudgetRepository(database, today = { TODAY }, now = { 1L }), database)
        } finally {
            database.close()
        }
    }

private suspend fun kotlinx.coroutines.CoroutineScope.hold(
    repository: LocalBudgetRepository,
    database: TandemDatabase,
) {
    val started = AtomicInteger()
    val finished = AtomicInteger()
    val active = AtomicInteger()
    val mostActive = AtomicInteger()
    val lastSize = AtomicInteger()
    var held: Pair<List<SearchableBudgetTransaction>?, List<SearchableBudgetTransaction>?> = null to null
    var peak = 0L
    val runtime = Runtime.getRuntime()
    val sampler =
        launch(Dispatchers.Default) {
            while (true) {
                peak = maxOf(peak, runtime.totalMemory() - runtime.freeMemory())
                delay(SAMPLE_MS)
            }
        }
    val sharedList = launch(Dispatchers.Default) { repository.observeSearchableTransactions("budget").collect { held = held.second to it } }
    val dashboard =
        launch(Dispatchers.Default) {
            repository.observeRecordChanges("budget").conflate().collect {
                started.incrementAndGet()
                mostActive.accumulateAndGet(active.incrementAndGet(), ::maxOf)
                try {
                    val budget = repository.readFormulaBudget("budget", TODAY, WaitingEdits(), ActualRelease.newest)
                    defaultCards(budget)
                    lastSize.set(budget.transactions.size)
                    finished.incrementAndGet()
                } finally {
                    active.decrementAndGet()
                }
            }
        }
    var batches = 0
    while (batches < MIN_BATCHES || (finished.get() == 0 && batches < MAX_BATCHES)) {
        database.budgetRecordDao().putAll(newRows(batches++))
        delay(WRITE_GAP_MS)
    }
    val shownWhileWriting = finished.get()
    var polls = 0
    while (lastSize.get() != PROBE_TRANSACTIONS + batches * BATCH_ROWS && polls++ < SETTLE_POLLS) delay(POLL_MS)
    dashboard.cancel()
    sharedList.cancel()
    sampler.cancel()
    println("started=${started.get()} finished=${finished.get()} shownWhileWriting=$shownWhileWriting mostActive=${mostActive.get()}")
    println("lastResultIsFinalState=${lastSize.get() == PROBE_TRANSACTIONS + batches * BATCH_ROWS} batches=$batches")
    println("peakHeapMB=${peak / MEGABYTE} sharedListsHeld=${listOfNotNull(held.first, held.second).size}")
    println("done ${runtime.maxMemory() / MEGABYTE}MB")
}
