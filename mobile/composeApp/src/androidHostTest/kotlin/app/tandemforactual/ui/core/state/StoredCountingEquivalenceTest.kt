package app.tandemforactual.ui.core.state

import androidx.room3.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import app.tandemforactual.data.counting.CountingWindow
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.planning.ExchangeRate
import app.tandemforactual.data.planning.MonthStart
import app.tandemforactual.data.queued.QueuedBudgetEdit
import app.tandemforactual.data.queued.QueuedEditKind
import app.tandemforactual.data.queued.WaitingEdits
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.RemoteBudgetRecord
import app.tandemforactual.data.store.applyFullSnapshot
import app.tandemforactual.data.store.observeSearchableTransactions
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class StoredCountingEquivalenceTest {
    private val records =
        CountingRecordSet(
            listOf(
                record("category", "salary", json = """{"cat_group":"income"}"""),
                record("category", "groceries", json = """{"cat_group":"living"}"""),
                record("category", "dining", json = """{"cat_group":"living"}"""),
                record("category", "fuel", json = """{"cat_group":"living"}"""),
            ),
            listOf(record("category_group", "income", json = """{"is_income":1}""")),
            listOf(
                record("payee", "employer", json = """{"name":"Northwind Payroll"}"""),
                record("payee", "traders", json = """{"name":"Trader Joe's"}"""),
                record("payee", "to-savings", json = """{"name":"","transfer_acct":"savings"}"""),
                record("payee", "to-brokerage", json = """{"name":"","transfer_acct":"brokerage"}"""),
                record("payee", "opening", json = """{"name":"Starting Balance"}"""),
            ),
            listOf(
                record("account", "checking", json = """{"name":"Joint checking"}"""),
                record("account", "savings", json = """{"name":"Emergency fund"}"""),
                record("account", "euro", json = """{"name":"Travel card"}"""),
                record("account", "brokerage", json = """{"name":"Index fund","offbudget":1}"""),
                record("account", "old-card", json = """{"name":"Old card","closed":1}"""),
            ),
        )

    private fun generated(): List<RemoteBudgetRecord> =
        (0 until MONTHS).flatMap { month ->
            val date = "2026-%02d-%02d".format(month % 12 + 1, month % 27 + 1)
            listOf(
                row("pay-$month", "checking", date, 310_000, "salary", "employer"),
                row("food-$month", "checking", date, -(6_348L + month), "groceries", "traders"),
                row("out-$month", "checking", date, -20_000, null, "to-savings"),
                row("in-$month", "savings", date, 20_000, null, "to-savings"),
                row("invest-$month", "checking", date, -15_000, null, "to-brokerage"),
                row("meal-$month", "euro", date, -(4_120L + month), "dining", null),
                row("old-$month", "old-card", date, -(900L + month), "fuel", null),
                row("loose-$month", "checking", date, -(250L + month), null, null),
            )
        } + split() + row("open", "checking", "2026-01-01", 500_000, null, "opening")

    private fun split() =
        listOf(
            body("split", "checking", "2026-12-03", -9_000, null, null, ""","isParent":true"""),
            body("split-a", "checking", "2026-12-03", -6_000, "groceries", null, ""","parent_id":"split""""),
            body("split-b", "checking", "2026-12-03", -3_000, "dining", null, ""","parent_id":"split""""),
        )

    private fun row(
        id: String,
        account: String,
        date: String,
        amount: Long,
        category: String?,
        payee: String?,
    ) = body(id, account, date, amount, category, payee, "")

    private fun body(
        id: String,
        account: String,
        date: String,
        amount: Long,
        category: String?,
        payee: String?,
        extra: String,
    ) = RemoteBudgetRecord(
        budgetId = BUDGET,
        recordType = "transaction",
        recordId = id,
        revision = "r-$id",
        bodyJson =
            buildString {
                append("""{"id":"$id","account":"$account","date":"${date.replace("-", "")}","amount":$amount""")
                category?.let { append(""","category":"$it"""") }
                payee?.let { append(""","payee":"$it"""") }
                append(extra).append("}")
            },
        generation = "g",
        recordDate = date,
        accountId = account,
        categoryId = category,
        payeeId = payee,
        amountMinor = amount,
    )

    private fun inputs(
        rows: CountingRows,
        deletes: WaitingEdits,
    ) = CountingInputs(
        BUDGET,
        rows,
        records,
        mapOf("euro" to "EUR", "checking" to "USD", "savings" to "USD"),
        "USD",
        listOf(ExchangeRate("EUR", "USD", "1.08", "2026-01-01")),
        MonthStart(15, previousWorkingDay = true),
        "2026-12-20",
        deletes = deletes,
    )

    @Test
    fun aGeneratedBudgetCountsTheSameFromStoredRowsAsFromEveryLoadedRow() =
        runBlocking {
            val database =
                Room
                    .inMemoryDatabaseBuilder<TandemDatabase>()
                    .setDriver(AndroidSQLiteDriver())
                    .setQueryCoroutineContext(Dispatchers.IO)
                    .build()
            try {
                val repository = LocalBudgetRepository(database) { 100L }
                repository.applyFullSnapshot(BUDGET, "g", "c1", null, generated())
                val loaded = repository.observeSearchableTransactions(BUDGET).first()
                val deletes =
                    WaitingEdits(
                        listOf(
                            QueuedBudgetEdit(QueuedEditKind.DELETE_CATEGORY, "dining", "groceries", null, "delete-dining"),
                            QueuedBudgetEdit(QueuedEditKind.DELETE_CATEGORY, "fuel", null, null, "delete-fuel"),
                        ),
                    ).deletes()

                val old = requireNotNull(inputs(CountingRows.Held(loaded), deletes).build())
                val new = requireNotNull(inputs(CountingRows.Stored(repository, 1), deletes).build())

                assertTrue(old.counting.book.transactions.size > MONTHS * 6, "${old.counting.book.transactions.size} counted rows")
                assertEquals(old.counting.book.transactions, new.counting.book.transactions)
                assertEquals(old.counting.book.accounts, new.counting.book.accounts)
                assertEquals(old.counting.book.categories, new.counting.book.categories)
                assertEquals(old.todayBalances, new.todayBalances)
                assertEquals(old.forecastStart, new.forecastStart)
                assertEquals(old.accountsTotal(old.todayBalances.byAccount.keys), new.accountsTotal(new.todayBalances.byAccount.keys))
                listOf(
                    CountingWindow("2026-11-15", "2026-12-14", soFar = false),
                    CountingWindow("2026-01-01", "2026-12-31", soFar = false),
                    CountingWindow("2026-12-15", "2026-12-20", soFar = true),
                ).forEach { assertEquals(old.counting.flows(it), new.counting.flows(it), "flows of $it") }
            } finally {
                database.close()
            }
        }

    private companion object {
        const val BUDGET = "budget"
        const val MONTHS = 14
    }
}
