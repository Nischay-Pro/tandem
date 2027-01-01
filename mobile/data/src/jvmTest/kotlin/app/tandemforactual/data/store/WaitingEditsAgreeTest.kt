package app.tandemforactual.data.store

import app.tandemforactual.data.actual.ActualRelease
import app.tandemforactual.data.json.longOrNull
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * A budget change, a move, a hold, a Copy last month and a delete of Gifts into Holiday travel, all waiting to sync,
 * read the same by the budget screen's month, the widget, formula cards, Ask Tandem and the alerts. Worked by hand from
 * Actual's envelope sheet: November's Gifts overspending no longer leaves To budget, and Holiday travel carries
 * November's 60.00 into December.
 */
class WaitingEditsAgreeTest {
    @Test
    fun everySurfaceReadsTheWaitingEditsAsTheBudgetScreenDoes() =
        withStoredBudget(records) { repository ->
            repository.queue(*waiting)

            val december = repository.queuedBudgetMonth(BUDGET, "2026-12")!!
            assertEquals(listOf(15_000L, 3_000L, 0L, -47_000L, -33_000L, 20_000L), december.summary())
            assertEquals(listOf(13_000L, -8_000L, 11_000L), december.figures("travel"))
            assertEquals(listOf(34_000L, -25_000L, 9_000L), december.figures("food"))
            assertEquals(listOf(25_000L, -19_000L, 6_000L), repository.queuedBudgetMonth(BUDGET, "2026-11")!!.figures("travel"))

            assertEquals(15_000L, budgetWidgetSummary(repository, mapOf("selectedBudgetId" to BUDGET), "2026-12-15")!!.readyToAssignMinor)

            val counting = storedCounting(repository, BUDGET, ACTUAL_PLAN)
            assertEquals(8_000L, counting.flows("2026-12", "2026-12-31").spendingByCategory["travel"])
            val formulas = repository.readFormulaBudget(BUDGET, "2026-12-20", counting.waiting, ActualRelease.newest)
            assertEquals<Any?>(11_000.0, formulas.monthCell("2026-12", "travel", "leftover"))

            val read = readPeriodMonths(repository, BUDGET, MONTHS, MONTHS, counting, "2026-12-31")
            assertEquals(listOf(6_000L, 11_000L), read.map { month -> month.categories.single { it.id == "travel" }.balanceMinor })
            assertEquals(emptyList<PeriodOverBudget>(), overBudgetCategories(read))
            val alerts = AppPreferencesStore(repository.database)
            assertEquals(emptyList<OverspentCategory>(), newlyOverspentCategories(repository, alerts, "test", BUDGET, "2026-12"))
        }

    @Test
    fun amountsHeldForReviewAreLeftOutEverywhereWhileADeleteStillCounts() =
        withStoredBudget(records) { repository ->
            repository.queue(waiting.last())
            val deleteOnly = repository.queuedBudgetMonth(BUDGET, "2026-12")!!

            listOf("uncertain", "conflict").forEach { held ->
                repository.queue(*waiting)
                val outbox = repository.database.outboxDao()
                repository.readPendingWrites(BUDGET).forEach { outbox.put(it.copy(status = held)) }

                assertEquals(listOf("delete"), repository.queuedBudgetEdits(BUDGET).map { it.operationId })
                assertEquals(deleteOnly, repository.queuedBudgetMonth(BUDGET, "2026-12"))
                val widget = budgetWidgetSummary(repository, mapOf("selectedBudgetId" to BUDGET), "2026-12-15")!!
                assertEquals(deleteOnly.number("toBudget"), widget.readyToAssignMinor)
                repository.readPendingWrites(BUDGET).forEach { outbox.put(it.copy(status = "queued")) }
            }
            assertEquals(waiting.size, repository.queuedBudgetEdits(BUDGET).size)
        }

    @Test
    fun savingTheQueueNeverLooksLikeAnotherBudget() =
        withStoredBudget(emptyList()) { repository ->
            repository.queue(*waiting)
            assertEquals(setOf(BUDGET), repository.localBudgetIds())

            repository.queue()
            repository.removeBudget(BUDGET)
            assertEquals(emptySet(), repository.localBudgetIds())
        }

    @Test
    fun aRejectedChangeIsLeftOutEverywhereWhateverItChanges() =
        withStoredBudget(records) { repository ->
            val synced = repository.queuedBudgetMonth(BUDGET, "2026-12")
            repository.queue(*waiting)
            val outbox = repository.database.outboxDao()
            repository.readPendingWrites(BUDGET).forEach { outbox.put(it.copy(status = "rejected")) }

            assertEquals(emptyList(), repository.queuedBudgetEdits(BUDGET))
            assertEquals(synced, repository.queuedBudgetMonth(BUDGET, "2026-12"))
        }

    @Test
    fun aMoveQueuedBehindAnUnknownAmountCountsFromTheSyncedAmounts() =
        withStoredBudget(records) { repository ->
            val (set, move) = waiting
            repository.queue(move)
            val moveOnly = repository.queuedBudgetMonth(BUDGET, "2026-12")!!
            repository.queue(set, move)
            val unknown = repository.readPendingWrites(BUDGET).single { it.operationId == set.operationId }
            repository.database.outboxDao().put(unknown.copy(status = "uncertain"))

            assertEquals(moveOnly, repository.queuedBudgetMonth(BUDGET, "2026-12"))
        }

    @Test
    fun withNothingWaitingTheSyncedOverspendingStillShows() =
        withStoredBudget(records) { repository ->
            val counting = storedCounting(repository, BUDGET, ACTUAL_PLAN)
            val read = readPeriodMonths(repository, BUDGET, MONTHS, MONTHS, counting, "2026-12-31")

            assertEquals(listOf(PeriodOverBudget("gifts", "Gifts", 2, 11_000L)), overBudgetCategories(read))
            val alerts = AppPreferencesStore(repository.database)
            assertEquals(listOf("gifts"), newlyOverspentCategories(repository, alerts, "test", BUDGET, "2026-12")!!.map { it.id })
        }

    private fun JsonObject.number(key: String) = this[key]?.jsonPrimitive?.longOrNull

    private fun JsonObject.summary() =
        listOf("toBudget", "forNextMonth", "lastMonthOverspent", "totalBudgeted", "totalSpent", "totalBalance").map { number(it) }

    private fun JsonObject.figures(id: String): List<Long?> {
        val category =
            this["categoryGroups"]!!
                .jsonArray
                .flatMap { it.jsonObject["categories"]!!.jsonArray }
                .map { it.jsonObject }
                .single { it["id"]?.jsonPrimitive?.content == id }
        return listOf(category.number("budgeted"), category.number("spent"), category.number("balance"))
    }

    private val waiting =
        arrayOf(
            queuedEdit("set", "SET_CATEGORY_AMOUNT", "food", """{"month":"2026-12","amountMinor":32000}"""),
            queuedEdit(
                "move",
                "MOVE_BUDGET_MONEY",
                "move",
                """{"month":"2026-12","fromCategoryId":"travel","toCategoryId":"food",""" + AMOUNT,
            ),
            queuedEdit("hold", "HOLD_BUDGET_NEXT_MONTH", "hold", """{"month":"2026-12","amountMinor":3000}"""),
            queuedEdit("copy", "COPY_BUDGET_MONTH", "copy", """{"month":"2026-12","categoryIds":["gifts"]}"""),
            queuedEdit("delete", "DELETE_CATEGORY", "gifts", target = "travel"),
        )

    private fun spend(
        id: String,
        category: String,
        date: String,
        amount: Long,
    ) = storedRecord("transaction", id, """{"date":"$date","account":"checking","category":"$category","amount":$amount}""")

    private val records =
        listOf(
            storedRecord("account", "checking", """{"id":"checking","name":"Checking"}"""),
            storedRecord("category-group", "fun", """{"id":"fun","name":"Fun"}"""),
            storedRecord("category-group", "everyday", """{"id":"everyday","name":"Everyday"}"""),
            storedRecord("category-group", "income", """{"id":"income","name":"Income","is_income":true}"""),
            storedRecord("category", "gifts", """{"id":"gifts","name":"Gifts","group_id":"fun"}""", "Gifts"),
            storedRecord("category", "travel", """{"id":"travel","name":"Holiday travel","group_id":"fun"}""", "Holiday travel"),
            storedRecord("category", "food", """{"id":"food","name":"Food","group_id":"everyday"}""", "Food"),
            storedRecord("category", "salary", """{"id":"salary","name":"Salary","group_id":"income","is_income":true}""", "Salary"),
            spend("n-gifts", "gifts", "2026-11-05", -15_000),
            spend("n-travel", "travel", "2026-11-06", -4_000),
            spend("n-food", "food", "2026-11-07", -30_000),
            spend("n-pay", "salary", "2026-11-01", 100_000),
            spend("d-gifts", "gifts", "2026-12-05", -2_000),
            spend("d-travel", "travel", "2026-12-06", -6_000),
            spend("d-food", "food", "2026-12-07", -25_000),
            spend("d-pay", "salary", "2026-12-01", 20_000),
            storedRecord("budget-month", "2026-11", NOVEMBER),
            storedRecord("budget-month", "2026-12", DECEMBER),
        )

    private companion object {
        const val BUDGET = "budget"
        val MONTHS = listOf("2026-11", "2026-12")
        const val AMOUNT = """"amountMinor":2000}"""

        const val NOVEMBER =
            """{"month":"2026-11","toBudget":45000,"incomeAvailable":100000,"lastMonthOverspent":0,"forNextMonth":0,""" +
                """"heldByHand":0,"totalBudgeted":-55000,"totalSpent":-49000,"totalBalance":6000,"totalIncome":100000,""" +
                """"categoryGroups":[{"id":"fun","is_income":false,"categories":[""" +
                """{"id":"gifts","name":"Gifts","is_income":false,"budgeted":5000,"spent":-15000,"balance":-10000,"carryover":false},""" +
                """{"id":"travel","name":"Holiday travel","is_income":false,"budgeted":20000,"spent":-4000,"balance":16000,""" +
                """"carryover":false}]},{"id":"everyday","is_income":false,"categories":[""" +
                """{"id":"food","name":"Food","is_income":false,"budgeted":30000,"spent":-30000,"balance":0,"carryover":false}]},""" +
                """{"id":"income","is_income":true,"categories":[{"id":"salary","name":"Salary","is_income":true,"received":100000}]}]}"""

        const val DECEMBER =
            """{"month":"2026-12","toBudget":14000,"incomeAvailable":65000,"lastMonthOverspent":-10000,"forNextMonth":0,""" +
                """"heldByHand":0,"totalBudgeted":-41000,"totalSpent":-33000,"totalBalance":24000,"totalIncome":20000,""" +
                """"categoryGroups":[{"id":"fun","is_income":false,"categories":[""" +
                """{"id":"gifts","name":"Gifts","is_income":false,"budgeted":1000,"spent":-2000,"balance":-1000,"carryover":false},""" +
                """{"id":"travel","name":"Holiday travel","is_income":false,"budgeted":10000,"spent":-6000,"balance":20000,""" +
                """"carryover":false}]},{"id":"everyday","is_income":false,"categories":[""" +
                """{"id":"food","name":"Food","is_income":false,"budgeted":30000,"spent":-25000,"balance":5000,"carryover":false}]},""" +
                """{"id":"income","is_income":true,"categories":[{"id":"salary","name":"Salary","is_income":true,"received":20000}]}]}"""
    }
}
