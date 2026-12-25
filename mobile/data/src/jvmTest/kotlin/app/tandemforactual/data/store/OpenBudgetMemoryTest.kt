package app.tandemforactual.data.store

import app.tandemforactual.data.database.SearchableBudgetTransaction
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNotSame
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout

class OpenBudgetMemoryTest : LocalBudgetRepositoryFixtures() {
    private fun row(
        id: String,
        account: String?,
    ) = SearchableBudgetTransaction(
        recordId = id,
        recordDate = String("2026-10-01".toCharArray()),
        accountId = account?.let { String(it.toCharArray()) },
        categoryId = String("groceries".toCharArray()),
        payeeId = null,
        amountMinor = -6_348L,
        notes = "Weekly shop",
        cleared = true,
        reconciled = false,
        approved = true,
        matched = false,
        transfer = false,
    )

    @Test
    fun rowsShareOneStringPerValueAndKeepEverythingElse() {
        val rows = listOf(row("a", "joint-checking"), row("b", "joint-checking"), row("c", null), row("d", "savings"))

        val shared = rows.sharingValues()

        assertEquals(rows, shared)
        assertSame(shared[0].accountId, shared[1].accountId)
        assertSame(shared[0].categoryId, shared[3].categoryId)
        assertSame(shared[0].recordDate, shared[2].recordDate)
        assertNull(shared[2].accountId)
        assertNull(shared[0].payeeId)
    }

    @Test
    fun theStringsAreNotKeptBetweenCalls() {
        val first = listOf(row("a", "joint-checking")).sharingValues().single()
        val second = listOf(row("a", "joint-checking")).sharingValues().single()

        assertNotSame(first.accountId, second.accountId)
    }

    @Test
    fun aChangeIsObservedAndNothingStaleIsLeftAfterAnEqualOne() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 100L }
                repository.applySnapshot(BUDGET, GENERATION, "c1", listOf(transaction(bodyJson = """{"id":"txn-1","notes":"first"}""")))
                val seen = mutableListOf<List<SearchableBudgetTransaction>>()
                val collecting = launch(Dispatchers.Default) { repository.observeSearchableTransactions(BUDGET).collect { seen += it } }

                suspend fun untilLatest(notes: String) =
                    withTimeout(WAIT_MILLIS) { while (seen.lastOrNull()?.singleOrNull()?.notes != notes) delay(POLL_MILLIS) }
                untilLatest("first")
                repository.applySnapshot(BUDGET, GENERATION, "c2", listOf(transaction(bodyJson = """{"id":"txn-1","notes":"second"}""")))
                untilLatest("second")
                repository.applySnapshot(BUDGET, GENERATION, "c3", listOf(transaction(bodyJson = """{"id":"txn-1","notes":"second"}""")))
                delay(SETTLE_MILLIS)
                repository.applySnapshot(BUDGET, GENERATION, "c4", listOf(transaction(bodyJson = """{"id":"txn-1","notes":"third"}""")))
                untilLatest("third")

                collecting.cancel()
                assertTrue(seen.all { it.size == 1 })
                assertEquals(listOf("first", "second", "third"), seen.map { it.single().notes }.distinct())
            } finally {
                withContext(Dispatchers.IO) { database.close() }
            }
        }

    @Test
    fun aBudgetWithoutCategoriesListsEveryTransactionWithoutTheServersBodies() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 100L }
                val filler = "x".repeat(BODY_FILLER)
                val payees = listOf("Trader Joe's", "Shell", "Car insurance")
                val imported =
                    (1..300).map {
                        transaction(
                            recordId = "imported-%03d".format(it),
                            date = "2026-10-%02d".format(it % 28 + 1),
                            categoryId = null,
                            payeeId = payees[it % payees.size],
                            amountMinor = -(it * 137L),
                            bodyJson = """{"id":"imported-$it","notes":"Receipt $it","imported_description":"$filler"}""",
                        )
                    }
                repository.applySnapshot(BUDGET, GENERATION, "c1", imported)
                repository.enqueueWrite(newTransaction("typed-by-hand"))

                val observed = repository.findUncategorizedTransactions(BUDGET, limit = 1_000)

                assertEquals(301, observed.size)
                assertTrue(observed.filter { it.recordId.startsWith("imported") }.all { it.remoteJson == null && it.amountMinor != null })
                assertEquals(imported.map { it.recordId }.toSet() + "typed-by-hand", observed.map { it.recordId }.toSet())
                assertNotNull(observed.single { it.recordId == "typed-by-hand" }.localJson)
                assertEquals(observed, repository.observeUncategorizedTransactions(BUDGET, limit = 1_000).first())
            } finally {
                database.close()
            }
        }

    @Test
    fun aBigImportIsReadAsAWindowAndACountThatLeavesOutOffBudgetAccounts() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 100L }
                val imported =
                    (1..450).map {
                        transaction(
                            recordId = "imported-%03d".format(it),
                            date = "2026-10-%02d".format(it % 28 + 1),
                            categoryId = null,
                            amountMinor = -(it * 137L),
                            bodyJson = """{"id":"imported-$it"}""",
                        )
                    }
                val tracked = (1..60).map { transaction(recordId = "tracked-$it", accountId = "pension", categoryId = null) }
                val accounts =
                    listOf(
                        RemoteBudgetRecord(BUDGET, "account", "checking", "r", """{"id":"checking","offbudget":false}""", GENERATION),
                        RemoteBudgetRecord(BUDGET, "account", "pension", "r", """{"id":"pension","offbudget":true}""", GENERATION),
                    )
                repository.applySnapshot(BUDGET, GENERATION, "c1", accounts + imported + tracked)

                val window = repository.findUncategorizedTransactions(BUDGET)

                assertEquals(UNCATEGORIZED_WINDOW, window.size)
                assertTrue(window.none { it.recordId.startsWith("tracked") })
                assertEquals(450L, repository.countUncategorized(BUDGET))
                assertEquals(450L, repository.observeUncategorizedCount(BUDGET).first())
                val dates = window.mapNotNull { it.recordDate }
                assertEquals(window.size, dates.size)
                assertEquals(dates.sortedDescending(), dates)
            } finally {
                database.close()
            }
        }

    @Test
    fun theWindowReadsOnPastWhatWasSkippedAndLeavesOutRowsWithoutAnAmount() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 100L }
                val imported =
                    (1..450).map {
                        transaction(
                            recordId = "imported-%03d".format(it),
                            categoryId = null,
                            amountMinor = -(it * 137L),
                            bodyJson = """{"id":"x"}""",
                        )
                    }
                val noAmount =
                    transaction(recordId = "no-amount", categoryId = null, bodyJson = """{"id":"no-amount"}""").copy(amountMinor = null)
                repository.applySnapshot(BUDGET, GENERATION, "c1", imported + noAmount)

                val skippedTwoHundred = repository.findUncategorizedTransactions(BUDGET, UNCATEGORIZED_WINDOW + 200)
                val skippedAll = repository.findUncategorizedTransactions(BUDGET, UNCATEGORIZED_WINDOW + 450)

                assertEquals(400, skippedTwoHundred.size)
                assertEquals(450, skippedAll.size)
                assertTrue(skippedAll.none { it.recordId == "no-amount" })
                assertEquals(450L, repository.countUncategorized(BUDGET))
            } finally {
                database.close()
            }
        }

    @Test
    fun anAccountIsOffBudgetForATrueFlagOrTheTextTrueButNotForOneOrNothing() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 100L }
                val flags =
                    mapOf(
                        "pension" to """"offbudget":true""",
                        "mortgage" to """"offbudget":"true"""",
                        "brokerage" to """"offBudget":true""",
                        "checking" to """"offbudget":1""",
                        "savings" to """"name":"Savings"""",
                    )
                val accounts =
                    flags.map { (id, flag) -> RemoteBudgetRecord(BUDGET, "account", id, "r", """{"id":"$id",$flag}""", GENERATION) }
                val readable = RemoteBudgetRecord(BUDGET, "account", "broken", "r", """{"id":"broken"}""", GENERATION)
                val rows =
                    (flags.keys + "broken").map {
                        transaction(recordId = "t-$it", accountId = it, categoryId = null, bodyJson = """{"id":"t-$it"}""")
                    }
                repository.applySnapshot(BUDGET, GENERATION, "c1", accounts + readable + rows)
                val stored = repository.findRecords(BUDGET, "account").single { it.recordId == "broken" }
                database.budgetRecordDao().put(stored.copy(remoteJson = """{"id":"broken","offbudget":"""))

                val listed = repository.findUncategorizedTransactions(BUDGET).map { it.accountId }.toSet()

                assertEquals(setOf("checking", "savings", "broken"), listed)
                assertEquals(3L, repository.countUncategorized(BUDGET))
            } finally {
                database.close()
            }
        }

    @Test
    fun aTransferToAnOffBudgetAccountStillNeedsACategoryWhateverTheFlagIsCalled() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 100L }

                fun record(
                    type: String,
                    id: String,
                    extra: String = "",
                ) = RemoteBudgetRecord(BUDGET, type, id, "r", """{"id":"$id"$extra}""", GENERATION)

                fun toPayee(id: String) = transaction(recordId = "t-$id", payeeId = id, categoryId = null, bodyJson = """{"id":"t-$id"}""")
                val records =
                    listOf(
                        record("account", "checking"),
                        record("account", "savings"),
                        record("account", "brokerage", ""","offBudget":true"""),
                        record("payee", "to-savings", ""","transfer_acct":"savings""""),
                        record("payee", "to-brokerage", ""","transfer_acct":"brokerage""""),
                        toPayee("to-savings"),
                        toPayee("to-brokerage"),
                    )
                repository.applySnapshot(BUDGET, GENERATION, "c1", records)

                val listed = repository.findUncategorizedTransactions(BUDGET).map { it.recordId }

                assertEquals(listOf("t-to-brokerage"), listed)
            } finally {
                database.close()
            }
        }

    private fun newTransaction(id: String): LocalWriteRequest {
        val json = """{"id":"$id","account":"checking","date":"2026-12-20","amount":-1000}"""
        return createRequest(recordId = id).copy(
            operationId = "op-$id",
            idempotencyKey = "key-$id",
            patchJson = json,
            optimisticJson = json,
            optimisticProjection = LocalRecordProjection("2026-12-20", "checking", null, null, -1000L, null),
        )
    }

    private companion object {
        const val BODY_FILLER = 200
        const val WAIT_MILLIS = 10_000L
        const val POLL_MILLIS = 20L
        const val SETTLE_MILLIS = 700L
    }
}
