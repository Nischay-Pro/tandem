package app.tandemforactual.ui.feature.budget

import app.tandemforactual.data.planning.AccountKind
import app.tandemforactual.ui.core.state.LiveAccountSummary
import app.tandemforactual.ui.core.state.LiveScheduleSummary
import app.tandemforactual.ui.feature.insights.cashFlowEvents
import kotlin.test.Test
import kotlin.test.assertEquals

class BillsStillDueTest {
    private val today = "2026-12-15"

    private fun rule(
        frequency: String,
        start: String,
    ) = """{"start":"$start","frequency":"$frequency","interval":1,"patterns":[],""" +
        """"skipWeekend":false,"weekendSolveMode":"after","endMode":"never"}"""

    private fun bill(
        id: String,
        next: String,
        rule: String,
        amount: Long = -1_000,
    ) = LiveScheduleSummary(id, id, next, rule, "checking", null, null, amount, null, "is", true)

    private fun cashFlowBillsThisMonth(schedules: List<LiveScheduleSummary>): Long {
        val accounts = listOf(LiveAccountSummary("checking", "Checking", 0, AccountKind.BANK, offBudget = false))
        return -cashFlowEvents(schedules, accounts, today, "2026-12-31").sumOf { it.amountMinor.coerceAtMost(0) }
    }

    private fun assertMatchesCashFlow(
        expected: BillsStillDue,
        schedules: List<LiveScheduleSummary>,
    ) {
        assertEquals(expected, billsStillDue(schedules, today))
        assertEquals(expected.totalMinor, cashFlowBillsThisMonth(schedules))
    }

    @Test
    fun anOverdueMonthlyBillCountsItsMissedPaymentOnce() {
        assertMatchesCashFlow(BillsStillDue(1_000, 1_000), listOf(bill("rent", "2026-12-01", rule("monthly", "2026-11-01"))))
    }

    @Test
    fun anOverdueBillAlsoDueLaterThisMonthCountsTheMissedPaymentOnceAndEachLaterOne() {
        val gym = bill("gym", "2026-12-07", rule("weekly", "2026-11-02"), amount = -500)
        assertMatchesCashFlow(BillsStillDue(1_500, 500), listOf(gym))
    }

    @Test
    fun withNoOverdueBillsOnlyTheRestOfTheMonthCounts() {
        val schedules =
            listOf(
                bill("phone", "2026-12-20", rule("monthly", "2026-11-20")),
                bill("rent", "2027-01-01", rule("monthly", "2026-11-01")),
                bill("salary", "2026-12-28", rule("monthly", "2026-11-28"), amount = 5_000),
            )
        assertMatchesCashFlow(BillsStillDue(1_000, 0), schedules)
    }
}
