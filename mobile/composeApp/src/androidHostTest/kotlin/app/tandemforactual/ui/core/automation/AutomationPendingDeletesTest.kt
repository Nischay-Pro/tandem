package app.tandemforactual.ui.core.automation

import androidx.room3.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import app.tandemforactual.data.counting.CategoryBudgetMove
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.planning.CountingPlan
import app.tandemforactual.data.planning.MonthStart
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.RemoteBudgetRecord
import app.tandemforactual.data.store.applyFullSnapshot
import app.tandemforactual.data.store.replaceBudgetMutationQueue
import app.tandemforactual.ui.core.session.BudgetReorderKind
import app.tandemforactual.ui.core.session.BudgetReorderQueueState
import app.tandemforactual.ui.core.session.QueuedBudgetReorder
import app.tandemforactual.ui.core.session.budget.storedCategoryDeletes
import app.tandemforactual.ui.core.session.budgetMutationItem
import app.tandemforactual.ui.core.session.encodeBudgetReorderQueueMetadata
import app.tandemforactual.ui.core.session.enqueue
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Shortcuts and Siri read a delete of Gifts into Holiday travel still waiting to sync as Actual will once it does. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-rUS")
class AutomationPendingDeletesTest {
    @Test
    fun spendingAnswersCountGiftsUnderHolidayTravel() =
        withDatabase { database ->
            val repository = LocalBudgetRepository(database) { 1L }
            repository.applyFullSnapshot(BUDGET, "generation-1", "cursor-1", null, records)
            val delete = QueuedBudgetReorder(BUDGET, "scope", BudgetReorderKind.DELETE_CATEGORY, "gifts", "travel", emptyList(), null)
            val state = BudgetReorderQueueState().enqueue(delete)
            repository.replaceBudgetMutationQueue(listOf(budgetMutationItem(delete)), encodeBudgetReorderQueueMetadata(state))

            val deletes = repository.storedCategoryDeletes(BUDGET)
            assertEquals(mapOf("gifts" to "travel"), deletes.transfers)
            assertEquals(listOf(CategoryBudgetMove(setOf("gifts"), "travel")), deletes.budgetMoves)
            val travel = readAutomationBudget(database, BUDGET, AutomationReadInput(category = "travel"), "2026-12-21", PLAN)
            assertEquals(79_138L, travel.spentMinor)
            assertEquals(81_638L, readAutomationBudget(database, BUDGET, AutomationReadInput(), "2026-12-21", PLAN).spentMinor)
            assertEquals(emptyMap(), repository.storedCategoryDeletes("other").transfers)
        }

    @Test
    fun aDeleteBeingSentAndMadeOnThisDeviceReadsTheServerIds() =
        withDatabase { database ->
            val repository = LocalBudgetRepository(database) { 1L }
            repository.applyFullSnapshot(BUDGET, "generation-1", "cursor-1", null, records)
            val delete =
                QueuedBudgetReorder(BUDGET, "scope", BudgetReorderKind.DELETE_CATEGORY, "local-gifts", "local-travel", emptyList(), null)
            val aliases = mapOf("$BUDGET::local-gifts" to "gifts", "$BUDGET::local-travel" to "travel")
            val state = BudgetReorderQueueState(categoryIdAliases = aliases).enqueue(delete)
            repository.replaceBudgetMutationQueue(listOf(budgetMutationItem(delete)), encodeBudgetReorderQueueMetadata(state))
            val outbox = database.outboxDao()
            outbox.put(outbox.find(delete.operationId)!!.copy(status = "sending"))

            val deletes = repository.storedCategoryDeletes(BUDGET)
            assertEquals(mapOf("gifts" to "travel"), deletes.transfers)
            assertEquals(setOf("gifts"), deletes.categoryIds)
            val travel = readAutomationBudget(database, BUDGET, AutomationReadInput(category = "travel"), "2026-12-21", PLAN)
            assertEquals(79_138L, travel.spentMinor)
        }

    private fun withDatabase(block: suspend (TandemDatabase) -> Unit) =
        runBlocking {
            val database =
                Room
                    .inMemoryDatabaseBuilder<TandemDatabase>()
                    .setDriver(AndroidSQLiteDriver())
                    .setQueryCoroutineContext(Dispatchers.IO)
                    .build()
            try {
                block(database)
            } finally {
                database.close()
            }
        }

    private val records =
        listOf(
            record("account", "checking", """{"id":"checking","name":"Checking"}"""),
            record("category-group", "fun", """{"id":"fun","name":"Fun"}"""),
            record("category", "gifts", """{"id":"gifts","name":"Gifts","cat_group":"fun"}"""),
            record("category", "travel", """{"id":"travel","name":"Holiday travel","cat_group":"fun"}"""),
            record("category", "food", """{"id":"food","name":"Food","cat_group":"fun"}"""),
            spend("present", "gifts", -60_738),
            spend("flight", "travel", -18_400),
            spend("lunch", "food", -2_500),
            record(
                "budget-month",
                "2026-12",
                """{"month":"2026-12","toBudget":0,"totalBudgeted":239400,"categoryGroups":[{"id":"fun","categories":[""" +
                    """{"id":"gifts","name":"Gifts","budgeted":0,"spent":-60738,"balance":-60738},""" +
                    """{"id":"travel","name":"Holiday travel","budgeted":229400,"spent":-18400,"balance":211000},""" +
                    """{"id":"food","name":"Food","budgeted":10000,"spent":-2500,"balance":7500}]}]}""",
            ),
        )

    private fun spend(
        id: String,
        categoryId: String,
        amount: Long,
    ) = RemoteBudgetRecord(
        budgetId = BUDGET,
        recordType = "transaction",
        recordId = id,
        revision = "revision-1",
        bodyJson = """{"id":"$id","account":"checking","category":"$categoryId","amount":$amount,"date":"2026-12-05"}""",
        generation = "generation-1",
        recordDate = "2026-12-05",
        accountId = "checking",
        categoryId = categoryId,
        amountMinor = amount,
        budgetMonth = "2026-12",
    )

    private fun record(
        type: String,
        id: String,
        body: String,
    ) = RemoteBudgetRecord(
        budgetId = BUDGET,
        recordType = type,
        recordId = id,
        revision = "revision-1",
        bodyJson = body,
        generation = "generation-1",
    )

    private companion object {
        const val BUDGET = "budget"
        val PLAN = CountingPlan.actual(MonthStart(1, false), "USD")
    }
}
