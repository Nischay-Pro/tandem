package app.tandemforactual.data.database

import androidx.room3.Room
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.findRecords
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

class BudgetRecordQueryPlanTest {
    @Test
    fun accountPagesWalkTheOrderedIndex() =
        withDatabase { database, connection ->
            database.budgetRecordDao().putAll(
                (0 until 8).map { category("c$it", """{"is_income":${it == 0}}""") } +
                    (0 until 200).map { transaction("t$it", "2026-01-%02d".format(it % 28 + 1), "c${it % 8}", -it.toLong()) },
            )
            val page =
                plan(
                    connection,
                    "SELECT * FROM budget_records WHERE budgetId = 'b' AND recordType = 'transaction' AND accountId = 'a' " +
                        "AND localDeleted = 0 ORDER BY recordDate DESC, sortOrder DESC, recordId ASC LIMIT 50 OFFSET 100",
                )
            assertTrue(page.any { "accountId_recordDate_sortOrder_recordId" in it }, page.toString())
            assertFalse(page.any { "TEMP B-TREE" in it }, page.toString())
            assertEquals(
                50,
                database
                    .budgetRecordDao()
                    .observeRecentTransactionsForAccount("b", "a", 50, 100)
                    .first()
                    .size,
            )
        }

    @Test
    fun theRealSplitAndBalanceQueriesUseTheirIndexes() =
        withDatabase { database, connection ->
            database.budgetRecordDao().putAll(
                (0 until 300).map { transaction("t$it", "2026-01-01", null, -1L) } +
                    (0 until 3).map { transaction("part$it", "2026-01-01", null, -1L).copy(parentId = "t7") },
            )
            val lookup = plan(connection, SPLIT_CHILDREN_SQL)
            assertTrue(lookup.any { "index_budget_records_budgetId_recordType_parentId" in it }, lookup.toString())
            assertEquals(3, database.budgetRecordDao().findSplitChildren("b", "t7").size)
            val sums = listOf(ActivityWindowSql.PLAIN_SUM_UNDATED, ActivityWindowSql.SPLIT_SUM_DATED, ActivityWindowSql.SPLIT_SUM_UNDATED)
            sums.plus(listOf(ACCOUNT_BALANCE_SQL, CLEARED_BALANCE_SQL)).forEach { sql ->
                val balance = plan(connection, sql)
                assertTrue(balance.any { "index_budget_records_budgetId_recordType_accountId" in it }, balance.toString())
            }
            val daily = plan(connection, ACCOUNT_DAILY_SQL)
            assertTrue(daily.any { "USING" in it && "index_budget_records" in it }, daily.toString())
        }

    @Test
    fun findRecordsMatchesEveryFilterShape() =
        withDatabase { database, connection ->
            database.budgetRecordDao().putAll(
                listOf(
                    transaction("jan", "2026-01-10", "c1", -1),
                    transaction("feb", "2026-02-10", "c2", -2),
                    transaction("mar", "2026-03-10", "c1", -3),
                    transaction("undated", null, "c1", -4),
                ),
            )
            val repository = LocalBudgetRepository(database) { 1L }

            suspend fun ids(
                fromDate: String? = null,
                throughDate: String? = null,
                categoryId: String? = null,
                accountId: String? = null,
                payeeId: String? = null,
            ) = repository
                .findRecords("b", "transaction", accountId, categoryId, payeeId, fromDate, throughDate)
                .map { it.recordId }
            assertEquals(listOf("mar", "feb", "jan", "undated"), ids())
            assertEquals(listOf("mar", "feb"), ids(fromDate = "2026-02-01"))
            assertEquals(listOf("feb"), ids(fromDate = "2026-02-01", throughDate = "2026-02-28"))
            assertEquals(listOf("feb", "jan"), ids(throughDate = "2026-02-28"))
            assertEquals(listOf("mar", "jan"), ids(fromDate = "2026-01-01", categoryId = "c1"))
            assertEquals(listOf("mar", "jan", "undated"), ids(accountId = "a", categoryId = "c1"))
            assertEquals(listOf("feb"), ids(accountId = "a", throughDate = "2026-02-28", fromDate = "2026-02-01"))
            assertEquals(emptyList<String>(), ids(accountId = "other"))
            assertEquals(emptyList<String>(), ids(payeeId = "p"))
            assertEquals(emptyList<String>(), ids(categoryId = "c1", payeeId = "p"))
            val payeeLatest =
                plan(
                    connection,
                    "SELECT categoryId FROM budget_records WHERE budgetId = 'b' AND recordType = 'transaction' AND payeeId = 'p' " +
                        "AND localDeleted = 0 ORDER BY recordDate DESC, sortOrder DESC, recordId ASC LIMIT 1",
                )
            assertTrue(payeeLatest.any { "payeeId_recordDate_sortOrder_recordId" in it }, payeeLatest.toString())
            assertFalse(payeeLatest.any { "TEMP B-TREE" in it }, payeeLatest.toString())
            val ranged =
                plan(
                    connection,
                    "SELECT * FROM budget_records WHERE budgetId = 'b' AND recordType = 'transaction' AND recordDate >= '2026-02-01' " +
                        "AND localDeleted = 0 ORDER BY recordDate DESC, sortOrder DESC, recordId ASC",
                )
            assertTrue(ranged.any { "recordDate>?" in it || "recordDate>=?" in it }, ranged.toString())
        }

    private fun withDatabase(block: suspend (TandemDatabase, SQLiteConnection) -> Unit) =
        runBlocking {
            val file = File.createTempFile("query-plan", ".db").apply { delete() }
            val database =
                openTandemDatabase(Room.databaseBuilder<TandemDatabase>(name = file.path).setQueryCoroutineContext(Dispatchers.IO))
            val connection = BundledSQLiteDriver().open(file.path)
            try {
                database.budgetRecordDao().observeVisibleCount("b", "transaction").first()
                block(database, connection)
            } finally {
                connection.close()
                database.close()
                listOf("", "-wal", "-shm").forEach { File(file.path + it).delete() }
            }
        }

    private fun plan(
        connection: SQLiteConnection,
        sql: String,
    ): List<String> =
        connection.prepare("EXPLAIN QUERY PLAN $sql").use { statement ->
            buildList { while (statement.step()) add(statement.getText(3)) }
        }

    private fun category(
        id: String,
        json: String,
    ) = BudgetRecordEntity("b", "category", id, json, "r", null, false, false, "g", null, null, null, null, null, null)

    private fun transaction(
        id: String,
        date: String?,
        categoryId: String?,
        amountMinor: Long,
    ) = BudgetRecordEntity(
        "b",
        "transaction",
        id,
        "{}",
        "r",
        null,
        false,
        false,
        "g",
        date,
        "a",
        categoryId,
        null,
        amountMinor,
        date?.take(7),
        transfer = false,
    )
}
