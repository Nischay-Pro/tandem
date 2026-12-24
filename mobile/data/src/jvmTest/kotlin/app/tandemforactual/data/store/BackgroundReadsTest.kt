package app.tandemforactual.data.store

import app.tandemforactual.data.counting.CountingBook
import app.tandemforactual.data.counting.CountingSources
import app.tandemforactual.data.counting.countingBook
import app.tandemforactual.data.planning.RecurringCharges
import app.tandemforactual.data.queued.WaitingEdits
import app.tandemforactual.data.queued.waitingGroupOf
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first

class BackgroundReadsTest {
    private val rent = "7d2c9a10-3b4e-4f55-9c1d-0e8a6b2f4c31"
    private val streaming = "a19f03de-52c7-4b6a-8d40-6c7e1f9b2a58"
    private val gym = "e4b8d7c2-1a93-4f0e-b5d6-93a0c2e71f84"
    private val toSavings = "0c5e8f21-77ab-4d39-a2c4-1b6f9d03e5a7"

    private val fixedRecords =
        listOf(
            storedRecord("account", "checking", """{"id":"checking","name":"Everyday Checking"}""", "Everyday Checking"),
            storedRecord("account", "savings", """{"id":"savings","name":"Savings","offbudget":true}""", "Savings"),
            storedRecord("category", "housing", """{"id":"housing","name":"Rent","cat_group":"bills"}""", "Rent"),
            storedRecord("category", "fun", """{"id":"fun","name":"Entertainment","cat_group":"usual"}""", "Entertainment"),
            storedRecord("category", "salary", """{"id":"salary","name":"Salary","is_income":true,"cat_group":"income"}""", "Salary"),
            storedRecord("category-group", "bills", """{"id":"bills","name":"Bills"}""", "Bills"),
            storedRecord("category-group", "usual", """{"id":"usual","name":"Usual Expenses"}""", "Usual Expenses"),
            storedRecord("category-group", "income", """{"id":"income","name":"Income","is_income":true}""", "Income"),
            storedRecord("payee", rent, """{"id":"$rent","name":"Harbour Lettings"}""", "Harbour Lettings"),
            storedRecord("payee", streaming, """{"id":"$streaming","name":"Northlight Video"}""", "Northlight Video"),
            storedRecord("payee", gym, """{"id":"$gym","name":"Fitness First"}""", "Fitness First"),
            storedRecord("payee", toSavings, """{"id":"$toSavings","name":"","transfer_acct":"savings"}"""),
            storedRecord(
                "transaction",
                "split",
                """{"id":"split","account":"checking","date":"2026-11-02","amount":-9000,"isParent":true}""",
            ),
            storedRecord(
                "transaction",
                "split-a",
                """{"id":"split-a","account":"checking","date":"2026-11-02","amount":-6000,"category":"fun","parent_id":"split"}""",
            ),
            storedRecord("transaction", "no-amount", """{"id":"no-amount","account":"checking","date":"2026-11-02"}"""),
            storedRecord("transaction", "no-date", """{"id":"no-date","account":"checking","amount":-100}"""),
            storedRecord(
                "transaction",
                "to-savings",
                """{"id":"to-savings","account":"checking","date":"2026-11-03","amount":-50000,"payee":"$toSavings","transferId":"x"}""",
            ),
        )

    private fun generated() =
        (0 until MONTHS).flatMap { month ->
            val months = FIRST_MONTH + month
            val date = "${months / 12}-${(months % 12 + 1).toString().padStart(2, '0')}-${(month % 3 + 3).toString().padStart(2, '0')}"
            listOf(
                charge("rent-$month", rent, "housing", date, -120_000),
                charge("tv-$month", streaming, "fun", date, if (month < MONTHS - 1) -1_199 else -1_399),
                charge("gym-$month", gym, null, date, -3_500 - month * 50),
                storedRecord(
                    "transaction",
                    "pay-$month",
                    """{"id":"pay-$month","account":"checking","date":"$date","amount":240000,"category":"salary"}""",
                ),
            )
        }

    private fun charge(
        id: String,
        payee: String,
        category: String?,
        date: String,
        amount: Int,
    ) = storedRecord(
        "transaction",
        id,
        """{"id":"$id","account":"checking","date":"$date","amount":$amount,"payee":"$payee"${category?.let {
            ""","category":"$it""""
        }.orEmpty()}}""",
    )

    private suspend fun LocalBudgetRepository.waitingEdits() {
        enqueueWrite(
            LocalWriteRequest(
                operationId = "op-new",
                idempotencyKey = "key-new",
                budgetId = "budget",
                recordType = "transaction",
                recordId = "new-shop",
                action = LocalWriteAction.CREATE,
                baseRevision = null,
                baseSnapshotJson = null,
                patchJson = """{"id":"new-shop","account":"checking","date":"2026-12-18","amount":-4200}""",
                optimisticJson = """{"id":"new-shop","account":"checking","date":"2026-12-18","amount":-4200}""",
                createdAtEpochMs = 1L,
                optimisticProjection = LocalRecordProjection("2026-12-18", "checking", null, null, -4_200L, null),
            ),
        )
        queue(queuedEdit("delete", "DELETE_CATEGORY", "fun", target = "housing"))
    }

    private suspend fun oldBook(
        repository: LocalBudgetRepository,
        sources: CountingSources,
    ): CountingBook {
        val rows = repository.observeSearchableTransactions("budget").first()
        val accounts = repository.findRecords("budget", "account")
        val classes = accountClassesOf(accounts, ACTUAL_PLAN.chosenKinds, ACTUAL_PLAN.linkedKinds)
        val synced = countingBook(rows, sources, classes, emptyMap())
        val edits = repository.queuedBudgetEdits("budget")
        val groups =
            synced.categories.values
                .mapNotNull { category -> category.groupId?.let { category.id to it } }
                .toMap()
        return WaitingEdits(edits, waitingGroupOf(groups, edits), repository.waitingActivityTotal("budget")).book(synced)
    }

    @Test
    fun countedRowsReadStraightFromTheDatabaseAreTheRowsOfTheOldRead() =
        withStoredBudget(fixedRecords + generated()) { repository ->
            repository.waitingEdits()
            val sources =
                countingSources(
                    repository.findRecords("budget", "category"),
                    repository.findRecords("budget", "category-group"),
                    repository.findRecords("budget", "payee"),
                    repository.findRecords("budget", "account"),
                )
            val old = oldBook(repository, sources)
            val counting = storedCounting(repository, "budget", ACTUAL_PLAN)

            assertTrue(old.transactions.size > MONTHS * 4, "the generated budget counts ${old.transactions.size} rows")
            assertEquals(old.transactions, counting.book.transactions)
            assertEquals(old.accounts, counting.book.accounts)
            assertEquals(old.categories, counting.book.categories)
            val oldWhole = countingBook(repository.observeSearchableTransactions("budget").first(), sources, emptyMap(), emptyMap())
            assertEquals(oldWhole.transactions, repository.readCountedTransactions("budget", sources.payees, null))
            val from = "2026-11-02"
            assertEquals(
                oldWhole.transactions.filter { it.date >= from },
                repository.readCountedTransactions("budget", sources.payees, from),
            )
        }

    @Test
    fun theChargeRowsFindTheRecurringChargesOfEveryTransaction() =
        withStoredBudget(fixedRecords + generated()) { repository ->
            repository.waitingEdits()
            val rows = repository.observeSearchableTransactions("budget").first()
            val today = "2027-01-10"
            val expected = RecurringCharges.find(rows, today)

            assertTrue(expected.any { it.priceRise != null }, "no price rise among $expected")
            assertTrue(expected.size >= 3, "only ${expected.size} recurring charges among $expected")
            assertEquals(expected, RecurringCharges.findInRows(repository.readChargeRows("budget"), today))
        }

    private companion object {
        const val MONTHS = 18
        const val FIRST_MONTH = 2025 * 12 + 6
    }
}
