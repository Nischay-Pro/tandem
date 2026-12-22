package app.tandemforactual.ui.core.state

import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.data.queued.WaitingActivity
import app.tandemforactual.data.queued.WaitingEdits
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * A November grocery shop that overspends Food and a December pay rise, both waiting to sync, read by the budget
 * screen, the months beside it and the reports exactly as once Actual has them.
 */
class WaitingTransactionsOnScreenTest {
    private val waiting = WaitingActivity(mapOf("2026-11" to mapOf("food" to -12_000L), "2026-12" to mapOf("salary" to 5_000L)))
    private val before = listOf(record("2026-11", NOVEMBER), record("2026-12", DECEMBER))
    private val after = listOf(record("2026-11", NOVEMBER_AFTER), record("2026-12", DECEMBER_AFTER))

    @Test
    fun theBudgetScreenReadsWaitingTransactionsAsTheSyncedMonths() {
        before.indices.forEach { index ->
            val shown = liveBudgetMonthSummary(before[index], emptyList(), emptyList(), monthHistory = before, activity = waiting)
            val synced = liveBudgetMonthSummary(after[index], emptyList(), emptyList(), monthHistory = after)

            assertEquals(synced?.figures(), shown?.figures())
        }
        val december = checkNotNull(liveBudgetMonthSummary(before[1], emptyList(), emptyList(), monthHistory = before, activity = waiting))
        assertEquals(53_000L, december.toBudgetMinor)
        assertTrue(
            december.groups
                .flatMap { it.categories }
                .single { it.id == "salary" }
                .pendingChanges,
        )
    }

    @Test
    fun theWalkStartsAtTheFirstMonthWithAWaitingTransaction() {
        assertEquals("2026-11", monthWalkStart(emptyList(), "2026-12", waiting))
        assertNull(monthWalkStart(emptyList(), "2026-11", waiting))
        assertNull(monthWalkStart(emptyList(), "2026-12"))
    }

    @Test
    fun reportsReadEveryMonthWithWaitingTransactions() {
        val shown = WaitingEdits(activity = waiting).recordMonths(before) { it == "2026-12" }
        val synced = WaitingEdits().recordMonths(after) { it == "2026-12" }

        assertEquals(synced.map { (id, month) -> id to month.numbers() }, shown.map { (id, month) -> id to month.numbers() })
    }

    private fun LiveBudgetMonthSummary.figures(): List<Any?> =
        listOf(
            toBudgetMinor,
            incomeAvailableMinor,
            totalBudgetedMinor,
            totalSpentMinor,
            totalBalanceMinor,
            totalIncomeMinor,
            lastMonthOverspentMinor,
            groups.flatMap { group -> group.categories.map { listOf(it.id, it.assignedMinor, it.activityMinor, it.balanceMinor) } },
        )

    private fun JsonObject.numbers(): List<String?> =
        listOf("toBudget", "incomeAvailable", "lastMonthOverspent", "totalSpent", "totalIncome").map { this[it]?.jsonPrimitive?.content } +
            getValue("categoryGroups").jsonArray.flatMap { it.jsonObject.getValue("categories").jsonArray }.flatMap { category ->
                listOf("budgeted", "spent", "received", "balance").map { category.jsonObject[it]?.jsonPrimitive?.content }
            }

    private fun record(
        id: String,
        json: String,
    ) = BudgetRecordEntity(
        budgetId = "budget",
        recordType = "budget-month",
        recordId = id,
        remoteJson = json,
        remoteRevision = "r-$id",
        localJson = null,
        localDeleted = false,
        remoteDeleted = false,
        syncGeneration = "generation",
        recordDate = null,
        accountId = null,
        categoryId = null,
        payeeId = null,
        amountMinor = null,
        budgetMonth = null,
    )

    private companion object {
        fun month(
            month: String,
            summary: String,
            food: String,
            received: Long,
        ) = """{"month":"$month",$summary,"categoryGroups":[{"id":"everyday","is_income":false,"categories":[""" +
            """{"id":"food","name":"Food","is_income":false,$food,"carryover":false}]},""" +
            """{"id":"income","is_income":true,"categories":[{"id":"salary","name":"Salary","is_income":true,"received":$received}]}]}"""

        val NOVEMBER =
            month(
                "2026-11",
                """"toBudget":70000,"incomeAvailable":100000,"lastMonthOverspent":0,"forNextMonth":0,"heldByHand":0,""" +
                    """"totalBudgeted":-30000,"totalSpent":-30000,"totalBalance":0,"totalIncome":100000""",
                """"budgeted":30000,"spent":-30000,"balance":0""",
                100_000,
            )
        val DECEMBER =
            month(
                "2026-12",
                """"toBudget":60000,"incomeAvailable":90000,"lastMonthOverspent":0,"forNextMonth":0,"heldByHand":0,""" +
                    """"totalBudgeted":-30000,"totalSpent":-25000,"totalBalance":5000,"totalIncome":20000""",
                """"budgeted":30000,"spent":-25000,"balance":5000""",
                20_000,
            )
        val NOVEMBER_AFTER =
            month(
                "2026-11",
                """"toBudget":70000,"incomeAvailable":100000,"lastMonthOverspent":0,"forNextMonth":0,"heldByHand":0,""" +
                    """"totalBudgeted":-30000,"totalSpent":-42000,"totalBalance":-12000,"totalIncome":100000""",
                """"budgeted":30000,"spent":-42000,"balance":-12000""",
                100_000,
            )
        val DECEMBER_AFTER =
            month(
                "2026-12",
                """"toBudget":53000,"incomeAvailable":95000,"lastMonthOverspent":-12000,"forNextMonth":0,"heldByHand":0,""" +
                    """"totalBudgeted":-30000,"totalSpent":-25000,"totalBalance":5000,"totalIncome":25000""",
                """"budgeted":30000,"spent":-25000,"balance":5000""",
                25_000,
            )
    }
}
