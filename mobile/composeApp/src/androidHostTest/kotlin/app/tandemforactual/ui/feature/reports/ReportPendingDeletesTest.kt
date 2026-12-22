package app.tandemforactual.ui.feature.reports

import app.tandemforactual.data.actual.ActualRelease
import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.data.database.SearchableBudgetTransaction
import app.tandemforactual.data.planning.CustomReport
import app.tandemforactual.data.planning.MonthStart
import app.tandemforactual.data.planning.ReportExtras
import app.tandemforactual.data.planning.ReportOptions
import app.tandemforactual.data.planning.ReportRange
import app.tandemforactual.ui.core.session.BudgetReorderKind
import app.tandemforactual.ui.core.session.BudgetReorderQueueState
import app.tandemforactual.ui.core.session.QueuedBudgetReorder
import app.tandemforactual.ui.core.session.enqueue
import app.tandemforactual.ui.core.state.CountingRecordSet
import app.tandemforactual.ui.core.state.ReportPeriodMode
import app.tandemforactual.ui.core.state.appCounting
import app.tandemforactual.ui.core.state.pendingCategoryDeletesFor
import app.tandemforactual.ui.core.state.record
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

/**
 * A delete of Gifts into Holiday travel waiting to sync. Gifts spent $607.38 with nothing budgeted and Holiday travel
 * spent $184.00 of $2,294.00, so once it syncs Actual shows Holiday travel at $791.38 of $2,294.00 and no Gifts.
 */
class ReportPendingDeletesTest {
    private val categories =
        listOf(
            record("category", "gifts", json = """{"name":"Gifts","cat_group":"fun"}"""),
            record("category", "travel", json = """{"name":"Holiday travel","cat_group":"fun"}"""),
            record("category", "food", json = """{"name":"Food","cat_group":"everyday"}"""),
        )
    private val groups = listOf(record("category_group", "fun"), record("category_group", "everyday"))
    private val records = CountingRecordSet(categories, groups, emptyList(), listOf(record("account", "checking", json = "{}")))
    private val rows = listOf(row("present", -60_738, "gifts"), row("flight", -18_400, "travel"), row("lunch", -2_500, "food"))
    private val month =
        budgetMonth(
            """{"categoryGroups":[{"id":"fun","categories":[{"id":"gifts","name":"Gifts","budgeted":0},""" +
                """{"id":"travel","name":"Holiday travel","budgeted":229400}]},""" +
                """{"id":"everyday","categories":[{"id":"food","name":"Food","budgeted":10000}]}]}""",
        )

    private fun queued(transferTo: String?) =
        BudgetReorderQueueState()
            .enqueue(
                QueuedBudgetReorder("budget", "budget-2026-12", BudgetReorderKind.DELETE_CATEGORY, "gifts", transferTo, emptyList(), null),
            ).pendingCategoryDeletesFor("budget", categories, groups)

    private fun counting(transferTo: String? = "travel") =
        appCounting(rows, records, emptyMap(), "USD", emptyList(), MonthStart(1, false), deletes = queued(transferTo))

    @Test
    fun spendingByCategoryAndTheForecastCountGiftsUnderHolidayTravel() {
        val flows = counting().flows(counting().window("2026-12", "2026-12-21"))

        assertEquals(mapOf("travel" to 79_138L, "food" to 2_500L), flows.spendingByCategory)
        assertEquals(81_638L, flows.spendingMinor)
    }

    @Test
    fun aDeleteWithoutATransferDropsGiftsAndItsRowsAsActualDoesForAnyDeletedCategory() {
        val flows = counting(transferTo = null).flows(counting().window("2026-12", "2026-12-21"))

        assertEquals(mapOf("travel" to 18_400L, "food" to 2_500L), flows.spendingByCategory)
    }

    @Test
    fun budgetedAndSpentShowsHolidayTravelWithTheMovedBudget() {
        val window = createReportWindow("2026-12", ReportPeriodMode.MONTH, 1)!!
        val counting = counting()
        val spending = counting.flows(counting.window("2026-12", "2026-12-21")).spendingByCategory

        val points = budgetedSpentPoints(listOf(month), spending, window, emptyMap(), countHidden = true, deletes = counting.deletes)

        assertEquals(
            listOf(BudgetedSpentPoint("travel", "Holiday travel", 229_400, 79_138), BudgetedSpentPoint("food", "Food", 10_000, 2_500)),
            points,
        )
    }

    @Test
    fun customReportsLeaveGiftsOutEvenWithEmptyRowsShown() {
        val counting = counting()
        val report = CustomReport("r", "By category", ReportRange.THIS_MONTH, options = ReportOptions(showEmpty = true))
        val budgets = reportBudgets(listOf(month), counting.deletes)

        val moved = counting.deletes.rows(rows)
        val result = runInPeriods(report, moved, counting, "2026-12-21", ActualRelease.ACTUAL_26_12, ReportExtras(budgets = budgets))

        val totals = result.rows.filter { it.special == null }.associate { it.key to it.totalMinor }
        assertEquals<Map<String?, Long>>(mapOf("travel" to -79_138L, "food" to -2_500L), totals)
        assertEquals(-81_638L, result.totalMinor)
        assertEquals(mapOf("travel" to 229_400L, "food" to 10_000L), budgets.budgeted["2026-12"])
    }

    @Test
    fun theReportsCacheKeyChangesWithTheQueuedDelete() {
        assertNotEquals(counting().reportCountingKey(), counting(transferTo = null).reportCountingKey())
        assertEquals(queued("travel"), counting().reportCountingKey().deletes)
    }

    private fun row(
        id: String,
        amount: Long,
        category: String,
    ) = SearchableBudgetTransaction(id, "2026-12-05", "checking", category, null, amount, null, null, null, null, null, false)

    private fun budgetMonth(json: String) =
        BudgetRecordEntity(
            budgetId = "budget",
            recordType = "budget-month",
            recordId = "2026-12",
            remoteJson = json,
            remoteRevision = "revision",
            localJson = null,
            localDeleted = false,
            remoteDeleted = false,
            syncGeneration = "generation",
            recordDate = null,
            accountId = null,
            categoryId = null,
            payeeId = null,
            amountMinor = null,
            budgetMonth = "2026-12",
        )
}
