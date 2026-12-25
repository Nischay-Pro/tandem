package app.tandemforactual.data.store

import app.tandemforactual.data.counting.AccountClass
import app.tandemforactual.data.counting.countingBook
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first

class CountedRowsTest {
    private val records =
        listOf(
            storedRecord("account", "checking", """{"id":"checking","name":"Joint checking"}""", "Joint checking"),
            storedRecord("account", "savings", """{"id":"savings","name":"Emergency fund"}""", "Emergency fund"),
            storedRecord("category", "groceries", """{"id":"groceries","name":"Groceries"}""", "Groceries"),
            storedRecord("payee", "traders", """{"id":"traders","name":"Trader Joe's"}""", "Trader Joe's"),
            storedRecord("payee", "to-savings", """{"id":"to-savings","name":"Transfer: Emergency fund","transfer_acct":"savings"}"""),
            storedRecord("payee", "opening", """{"id":"opening","name":"Starting Balance"}""", "Starting Balance"),
            transaction("t1", "2026-12-01", -6_348, "groceries", "traders"),
            transaction("t2", "2026-12-01", -4_120, "groceries", "traders"),
            transaction("t3", "2026-12-02", -50_000, null, "to-savings"),
            transaction("t4", "2026-01-01", 120_000, null, "opening"),
            storedRecord("transaction", "t5", """{"id":"t5","account":"checking","date":"2026-12-03","payee":"traders"}"""),
            storedRecord("transaction", "t6", """{"id":"t6","account":"checking","amount":-100,"payee":"traders"}"""),
        )

    private fun transaction(
        id: String,
        date: String,
        amount: Long,
        category: String?,
        payee: String,
    ): RemoteBudgetRecord {
        val extra = category?.let { ""","category":"$it"""" }.orEmpty()
        val body = """{"id":"$id","account":"checking","date":"$date","amount":$amount,"payee":"$payee"$extra}"""
        return storedRecord("transaction", id, body)
    }

    @Test
    fun theRowsReadFromTheDatabaseCountLikeTheStoredRows() =
        withStoredBudget(records) { repository ->
            val accounts = repository.findRecords("budget", "account")
            val sources =
                countingSources(emptyList(), emptyList(), repository.findRecords("budget", "payee"), accounts)
            val classes = accounts.associate { it.recordId to AccountClass.EVERYDAY }
            val loaded = repository.observeSearchableTransactions("budget").first()
            val stored = countingBook(loaded, sources, classes, emptyMap())

            val rows = requireNotNull(repository.findCountedTransactions("budget", sources.payees))
            val counted = countingBook(sources, classes, emptyMap(), rows)

            assertEquals(stored.transactions, counted.transactions)
            assertEquals(4, counted.transactions.size)
            assertEquals("savings", counted.transactions.first { it.id == "t3" }.transferAccountId)
            assertTrue(counted.transactions.first { it.id == "t4" }.startingBalance)
        }

    @Test
    fun repeatedAccountsDatesAndPayeesAreHeldOnce() =
        withStoredBudget(records) { repository ->
            val sources = countingSources(emptyList(), emptyList(), repository.findRecords("budget", "payee"), emptyList())

            val rows = requireNotNull(repository.findCountedTransactions("budget", sources.payees))
            val first = rows.first { it.id == "t1" }
            val second = rows.first { it.id == "t2" }

            assertSame(first.accountId, second.accountId)
            assertSame(first.date, second.date)
            assertSame(first.payeeId, second.payeeId)
            assertSame(first.categoryId, second.categoryId)
        }

    @Test
    fun aReadEndsQuietlyBeforeAndBetweenRowsWhenItsRepositoryStopsBeingCurrent() =
        withStoredBudget(records) { repository ->
            assertNull(repository.findCountedTransactions("budget", emptyList()) { false })

            var checks = 0
            assertNull(repository.findCountedTransactions("budget", emptyList()) { ++checks <= 2 })
            assertTrue(checks in 3..4, "stopped after $checks checks, not between the first rows")
            assertNotNull(repository.findCountedTransactions("budget", emptyList()) { true })
        }

    @Test
    fun aClosedDatabaseEndsTheReadQuietlyWhenItsRepositoryIsNoLongerCurrent() =
        withStoredBudget(records) { repository ->
            repository.database.close()
            var checks = 0

            assertNull(repository.findCountedTransactions("budget", emptyList()) { checks++ == 0 })
            assertTrue(checks >= 2)
        }
}
