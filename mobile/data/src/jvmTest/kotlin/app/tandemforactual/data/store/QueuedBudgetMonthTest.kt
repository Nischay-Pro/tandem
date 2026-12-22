package app.tandemforactual.data.store

import app.tandemforactual.data.queued.QueuedEditKind
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

class QueuedBudgetMonthTest : LocalBudgetRepositoryFixtures() {
    @Test
    fun widgetsShowTheMonthWithItsWaitingEditsInQueueOrder() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 1L }
                repository.applySnapshot(BUDGET, "generation", "1", months)
                val open = mapOf("selectedBudgetId" to BUDGET)

                assertEquals(5_000L, budgetWidgetSummary(repository, open, "2026-12-15")!!.readyToAssignMinor)
                assertEquals(emptyList(), repository.queuedBudgetEdits(BUDGET))

                repository.replaceBudgetMutationQueue(
                    listOf(
                        item("hold", "HOLD_BUDGET_NEXT_MONTH", "hold", """{\"month\":\"2026-12\",\"amountMinor\":4000}""", 1L),
                        item("set", "SET_CATEGORY_AMOUNT", "coffee", """{\"month\":\"2026-11\",\"amountMinor\":5000}""", 2L),
                        item("other", "SET_CATEGORY_AMOUNT", "coffee", """{\"month\":\"2026-12\",\"amountMinor\":1}""", 3L, "budget-2"),
                        item("hide", "HIDE_CATEGORY", "coffee", null, 4L),
                    ),
                    """{"operationOrder":["set","hold"]}""",
                )

                assertEquals(
                    listOf(QueuedEditKind.SET_CATEGORY_AMOUNT, QueuedEditKind.HOLD_BUDGET_NEXT_MONTH),
                    repository.queuedBudgetEdits(BUDGET).map { it.kind },
                )
                val december = repository.queuedBudgetMonth(BUDGET, "2026-12")!!
                assertEquals(0L, december["toBudget"]?.jsonPrimitive?.longOrNull)
                assertEquals(2_000L, december["forNextMonth"]?.jsonPrimitive?.longOrNull)
                assertEquals(0L, budgetWidgetSummary(repository, open, "2026-12-15")!!.readyToAssignMinor)
                assertEquals(7_000L, repository.queuedBudgetMonth(BUDGET, "2026-11")!!["toBudget"]?.jsonPrimitive?.longOrNull)
                assertNull(repository.queuedBudgetMonth(BUDGET, "2027-01"))
            } finally {
                database.close()
            }
        }

    private fun item(
        operationId: String,
        kind: String,
        itemId: String,
        payload: String?,
        createdAt: Long,
        budgetId: String = BUDGET,
    ) = LocalBudgetMutationOutboxItem(
        operationId = operationId,
        budgetId = budgetId,
        action = kind,
        recordId = itemId,
        patchJson =
            """{"moves":[{"kind":"$kind","itemId":"$itemId",""" +
                (payload?.let { """"payloadJson":"$it",""" } ?: "") +
                """"desiredOrder":[]}]}""",
        createdAtEpochMs = createdAt,
    )

    private val months =
        listOf(
            RemoteBudgetRecord(
                BUDGET,
                "budget-month",
                "2026-11",
                "r1",
                """{"month":"2026-11","toBudget":10000,"forNextMonth":0,"heldByHand":0,"categoryGroups":[""" +
                    """{"id":"bills","is_income":false,"categories":[""" +
                    """{"id":"rent","budgeted":40000,"spent":-40000,"balance":0,"carryover":false}]},""" +
                    """{"id":"food","is_income":false,"categories":[""" +
                    """{"id":"coffee","budgeted":2000,"spent":-1000,"balance":1000,"carryover":false}]}]}""",
                "generation",
            ),
            RemoteBudgetRecord(
                BUDGET,
                "budget-month",
                "2026-12",
                "r2",
                """{"month":"2026-12","toBudget":5000,"incomeAvailable":50000,"lastMonthOverspent":0,"forNextMonth":0,""" +
                    """"heldByHand":0,"totalBudgeted":-45000,"totalSpent":-20000,"totalBalance":26000,"totalIncome":40000,""" +
                    """"categoryGroups":[{"id":"bills","is_income":false,"categories":[""" +
                    """{"id":"rent","budgeted":40000,"spent":-18000,"balance":22000,"carryover":false}]},""" +
                    """{"id":"food","is_income":false,"categories":[""" +
                    """{"id":"coffee","budgeted":5000,"spent":-2000,"balance":4000,"carryover":false}]}]}""",
                "generation",
            ),
        )
}
