package app.tandemforactual.data.database

import androidx.room3.Room
import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.data.database.openTandemDatabase
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.observeAccountDailyActivity
import app.tandemforactual.data.store.observeRecordIds
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

class ReportAggregateQueryTest {
    @Test
    fun accountDayAggregatesExcludeTransfersAndDeletedRows() =
        runBlocking {
            val database =
                openTandemDatabase(
                    Room
                        .inMemoryDatabaseBuilder<TandemDatabase>()
                        .setQueryCoroutineContext(Dispatchers.IO),
                )
            try {
                database.budgetRecordDao().putAll(splitTransferAndDeletedRows())

                assertEquals(
                    listOf(
                        AccountDayAggregate("checking", "2026-06-04", -1_000),
                        AccountDayAggregate("checking", "2026-06-03", -3_000),
                        AccountDayAggregate("checking", "2026-05-09", -10_000),
                        AccountDayAggregate("checking", "2026-05-06", -4_000),
                        AccountDayAggregate("checking", "2026-05-05", 500_000),
                        AccountDayAggregate("checking", "2026-05-02", -2_500),
                        AccountDayAggregate("checking", "2026-05-01", -10_000),
                    ),
                    database.budgetRecordDao().observeAccountDailyActivity(BUDGET, "2026-06-30").first(),
                )
                val repository = LocalBudgetRepository(database) { 100L }
                assertEquals(
                    database.budgetRecordDao().observeAccountDailyActivity(BUDGET, "2026-06-30").first(),
                    repository.observeAccountDailyActivity(BUDGET, "2026-06-30").first(),
                )
                assertEquals(
                    database.budgetRecordDao().observeVisibleRecordIds(BUDGET, "transaction").first(),
                    repository.observeRecordIds(BUDGET, "transaction").first(),
                )
            } finally {
                database.close()
            }
        }

    private fun splitTransferAndDeletedRows() =
        listOf(
            transaction("groceries-a", "2026-05-01", "checking", "groceries", -10_000),
            transaction("groceries-b", "2026-05-02", "checking", "groceries", -2_500),
            transaction("income", "2026-05-05", "checking", null, 500_000),
            transaction("transfer", "2026-05-06", "checking", null, -4_000, transfer = true),
            transaction(
                "may-split-parent",
                "2026-05-09",
                "checking",
                null,
                -10_000,
                isParent = true,
                json = """{"is_parent":true}""",
            ),
            transaction(
                "may-split-groceries",
                "2026-05-09",
                "checking",
                "groceries",
                -6_000,
                json = """{"is_child":true,"parent_id":"may-split-parent"}""",
            ),
            transaction(
                "may-split-supplies",
                "2026-05-09",
                "checking",
                "supplies",
                -4_000,
                json = """{"is_child":true,"parent_id":"may-split-parent"}""",
            ),
            transaction("june-supplies", "2026-06-03", "checking", "supplies", -3_000),
            transaction(
                "june-split-parent",
                "2026-06-04",
                "checking",
                null,
                -1_000,
                isParent = true,
                json = """{"isParent":true}""",
            ),
            transaction(
                "june-split-groceries",
                "2026-06-04",
                "checking",
                "groceries",
                -700,
                json = """{"isChild":true,"parentId":"june-split-parent"}""",
            ),
            transaction(
                "june-split-supplies",
                "2026-06-04",
                "checking",
                "supplies",
                -300,
                json = """{"isChild":true,"parentId":"june-split-parent"}""",
            ),
            transaction("locally-deleted", "2026-05-07", "checking", "groceries", -8_000, localDeleted = true),
            transaction("remotely-deleted", "2026-05-08", "checking", "groceries", -9_000, remoteDeleted = true),
            transaction("other-budget", "2026-05-01", "checking", "groceries", -900_000, budgetId = "other"),
        )

    private fun transaction(
        recordId: String,
        date: String,
        accountId: String?,
        categoryId: String?,
        amountMinor: Long,
        transfer: Boolean = false,
        localDeleted: Boolean = false,
        remoteDeleted: Boolean = false,
        budgetId: String = BUDGET,
        isParent: Boolean = false,
        json: String = "{}",
    ) = BudgetRecordEntity(
        budgetId = budgetId,
        recordType = "transaction",
        recordId = recordId,
        remoteJson = if (localDeleted) null else json,
        remoteRevision = "revision-$recordId",
        localJson = null,
        localDeleted = localDeleted,
        remoteDeleted = remoteDeleted,
        syncGeneration = "generation",
        recordDate = date,
        accountId = accountId,
        categoryId = categoryId,
        payeeId = null,
        amountMinor = amountMinor,
        budgetMonth = date.take(7),
        transfer = transfer,
        isParent = isParent,
        parentId = Regex(""""parent(?:_i|I)d":"([^"]+)"""").find(json)?.groupValues?.get(1),
    )

    private companion object {
        const val BUDGET = "household"
    }
}
