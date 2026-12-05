package app.tandemforactual.ui.feature.insights

import app.tandemforactual.data.planning.AccountKind
import app.tandemforactual.ui.core.state.LiveAccountSummary
import app.tandemforactual.ui.core.state.LiveScheduleSummary
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class CashFlowEventsTest {
    private val monthly =
        """{"start":"2026-11-01","frequency":"monthly","interval":1,"patterns":[],""" +
            """"skipWeekend":false,"weekendSolveMode":"after","endMode":"never"}"""

    private fun schedule(
        id: String,
        next: String,
        account: String? = "checking",
        transferTo: String? = null,
        amount: Long? = -1_000,
        range: Pair<Long, Long>? = null,
    ) = LiveScheduleSummary(id, id, next, monthly, account, null, null, amount, range, "is", true, transferAccountId = transferTo)

    private fun account(id: String) = LiveAccountSummary(id, id, 0, AccountKind.BANK, offBudget = false)

    @Test
    fun projectsFromEachSchedulesNextDateAndCountsOnlyMovesInOrOutOfCountedAccounts() {
        val accounts = listOf(account("checking"), account("savings"))
        val schedules =
            listOf(
                schedule("rent", "2027-01-01"),
                schedule("phone", "2026-11-01", account = null, amount = null, range = -3_000L to -1_000L),
                schedule("save", "2026-12-15", transferTo = "savings"),
                schedule("card", "2027-01-01", transferTo = "visa"),
                schedule("brokerage", "2026-12-15", account = "brokerage"),
                schedule("withdraw", "2027-01-01", account = "brokerage", transferTo = "checking"),
            )

        val events = cashFlowEvents(schedules, accounts, "2026-12-10", "2027-01-15")

        assertEquals(
            listOf(
                FlowEvent("2026-12-10", "phone", "phone", -2_000, overdueSince = "2026-11-01"),
                FlowEvent("2027-01-01", "rent", "rent", -1_000),
                FlowEvent("2027-01-01", "phone", "phone", -2_000),
                FlowEvent("2027-01-01", "card", "card", -1_000),
                FlowEvent("2027-01-01", "withdraw", "withdraw", 1_000),
            ),
            events,
        )
    }

    @Test
    fun onlyTheMissedPaymentOfAnOverdueScheduleIsMarkedWithItsDueDate() {
        val schedules = listOf(schedule("rent", "2026-11-01"), schedule("phone", "2027-01-01"))

        val events = cashFlowEvents(schedules, listOf(account("checking")), "2026-12-10", "2027-01-15")

        assertEquals(
            listOf(
                FlowEvent("2026-12-10", "rent", "rent", -1_000, overdueSince = "2026-11-01"),
                FlowEvent("2027-01-01", "rent", "rent", -1_000),
                FlowEvent("2027-01-01", "phone", "phone", -1_000),
            ),
            events,
        )
    }

    @Test
    fun onlyAnOverduePaymentOpensItsScheduleWhenTapped() {
        val opened = mutableListOf<String>()
        val open: (String) -> Unit = { opened.add(it) }

        FlowEvent("2026-12-10", "rent", "Rent", -1_000, overdueSince = "2026-11-01").onTap(open)?.invoke()

        assertEquals(listOf("rent"), opened)
        assertNull(FlowEvent("2027-01-01", "rent", "Rent", -1_000).onTap(open))
    }

    @Test
    fun amountsComeInTheBudgetsCurrencyAndSchedulesWithoutARateAreLeftOut() {
        val schedules =
            listOf(
                schedule("rent", "2027-01-01"),
                schedule("tokyo rent", "2027-01-01", account = "yen", amount = -100_000),
                schedule("paris rent", "2027-01-01", account = "euro"),
            )
        val rates = mapOf("checking" to 1.0, "yen" to 0.01)
        val accounts = listOf(account("checking"), account("yen"), account("euro"))
        val inDollars: (String?, Long) -> Long? = { accountId, amount -> rates[accountId]?.let { (amount * it).toLong() } }

        val events = cashFlowEvents(schedules, accounts, "2026-12-10", "2027-01-15", inDollars)

        assertEquals(
            listOf(FlowEvent("2027-01-01", "rent", "rent", -1_000), FlowEvent("2027-01-01", "tokyo rent", "tokyo rent", -1_000)),
            events,
        )
        assertEquals(1, flowSign(schedule("card", "2027-01-01", transferTo = "visa"), setOf("checking")))
        assertNull(flowSign(schedule("save", "2027-01-01", transferTo = "savings"), setOf("checking", "savings")))
    }
}
