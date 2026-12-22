package app.tandemforactual.data.queued

import app.tandemforactual.data.database.BudgetRecordEntity
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.serialization.json.JsonObject

/** Queued Copy last month and "Disable current auto hold", each figure worked by hand from Actual's envelope sheet. */
class QueuedCopyTest {
    @Test
    fun aCopyWritesLastMonthsBudgetsIntoTheMonth() {
        val month = december.withQueuedEdits("2026-12", listOf(copy("2026-12", "rent", "coffee")), listOf(november))

        assertEquals(listOf(8_000L, -42_000L, 23_000L), month.totals())
        assertEquals(2_000L, month.row("coffee").long("budgeted"))
        assertEquals(1_000L, month.row("coffee").long("balance"))
        assertEquals(40_000L, month.row("rent").long("budgeted"))
    }

    @Test
    fun aCategoryTheCopyLeavesOutKeepsItsBudget() {
        val month = december.withQueuedEdits("2026-12", listOf(copy("2026-12", "rent")), listOf(november))

        assertEquals(listOf(5_000L, -45_000L, 26_000L), month.totals())
    }

    @Test
    fun aCopyTakesLastMonthAsTheEditsQueuedBeforeItLeaveIt() {
        val raise = set("coffee", "2026-11", 3_000)
        val copy = copy("2026-12", "rent", "coffee")
        val after = december.withQueuedEdits("2026-12", listOf(raise, copy), listOf(november))
        val before = december.withQueuedEdits("2026-12", listOf(copy, raise), listOf(november))

        assertEquals(listOf(6_000L, -43_000L, 25_000L), after.totals())
        assertEquals(3_000L, after.row("coffee").long("balance"))
        assertEquals(listOf(7_000L, -42_000L, 24_000L), before.totals())
        assertEquals(2_000L, before.row("coffee").long("balance"))
    }

    @Test
    fun aHoldIsCappedByToBudgetAsTheCopyBeforeItLeavesIt() {
        val copy = copy("2026-12", "coffee")
        val after = december.withQueuedEdits("2026-12", listOf(copy, hold(7_000)), listOf(november))
        val before = december.withQueuedEdits("2026-12", listOf(hold(7_000), copy), listOf(november))

        assertEquals(listOf(1_000L, 7_000L), listOf(after.long("toBudget"), after.long("forNextMonth")))
        assertEquals(listOf(3_000L, 5_000L), listOf(before.long("toBudget"), before.long("forNextMonth")))
    }

    @Test
    fun aCopyOfACopiedMonthTakesTheCopiedBudgets() {
        val edits = listOf(copy("2026-12", "coffee"), copy("2027-01", "rent", "coffee"))
        val month = january.withQueuedEdits("2027-01", edits, listOf(november, record("2026-12", december.toString())))

        assertEquals(listOf(-38_000L, -42_000L, 65_000L), month.totals())
        assertEquals(3_000L, month.row("coffee").long("balance"))
        assertEquals(62_000L, month.row("rent").long("balance"))
    }

    @Test
    fun aCopyWithoutLastMonthOrItsCategoriesChangesNothing() {
        val noCategories = edit(QueuedEditKind.COPY_BUDGET_MONTH, "2026-12", """{"month":"2026-12"}""")

        val empty = december.withQueuedEdits("2026-12", listOf(noCategories), listOf(november))
        val withoutNovember = december.withQueuedEdits("2026-12", listOf(copy("2026-12", "coffee")), emptyList())

        assertEquals(listOf(5_000L, -45_000L, 26_000L), empty.totals())
        assertEquals(listOf(5_000L, -45_000L, 26_000L), withoutNovember.totals())
    }

    @Test
    fun theWalkReachesTheMonthACopyTakes() {
        val copy = copy("2026-12", "coffee")

        assertEquals("2026-11", monthWalkStart(listOf(copy), "2026-12"))
        assertEquals("2026-11", monthWalkStart(listOf(copy, set("coffee", "2026-12", 5)), "2027-01"))
        assertNull(monthWalkStart(listOf(copy), "2026-11"))
        assertNull(monthWalkStart(listOf(edit(QueuedEditKind.COPY_BUDGET_MONTH, "copy")), "2026-12"))
    }

    @Test
    fun disablingTheAutomaticHoldReleasesThatMonthOnly() {
        val off = automatic.withQueuedEdits("2026-12", listOf(disableAutoHold("2026-12")), emptyList())
        val earlier = automatic.withQueuedEdits("2026-12", listOf(disableAutoHold("2026-11")), emptyList())
        val byHand = automatic.withQueuedEdits("2026-12", listOf(hold(20_000), disableAutoHold("2026-12")), emptyList())

        assertEquals(listOf(350_000L, 0L, 0L), off.held())
        assertEquals(false, off.row("salary").flag("carryover"))
        assertEquals(listOf(50_000L, 300_000L, 0L), earlier.held())
        assertEquals(true, earlier.row("salary").flag("carryover"))
        assertEquals(listOf(330_000L, 20_000L, 20_000L), byHand.held())
    }

    @Test
    fun theAutomaticHoldCountsWhatHoldingIncomeCategoriesReceived() {
        val change =
            monthChanges(listOf("2026-12" to automatic), listOf(disableAutoHold("2026-12")), emptyMap(), emptyMap(), envelope = true)

        assertEquals(300_000L, queuedMonthTotals(automatic, noMonthChanges, 0L, null).autoHeldMinor)
        assertEquals(0L, queuedMonthTotals(automatic, change, 0L, null).autoHeldMinor)
        assertEquals(0L, payload("""{"categoryGroups":[]}""").autoHeldMinor())
    }

    private fun JsonObject.totals() = listOf(long("toBudget"), long("totalBudgeted"), long("totalBalance"))

    private fun JsonObject.held() = listOf(long("toBudget"), long("forNextMonth"), long("heldByHand"))

    private fun JsonObject.row(id: String) = objects("categoryGroups").flatMap { it.objects("categories") }.first { it.text("id") == id }

    private fun copy(
        month: String,
        vararg categories: String,
    ) = edit(
        QueuedEditKind.COPY_BUDGET_MONTH,
        month,
        """{"month":"$month","categoryIds":[${categories.joinToString(",") { "\"$it\"" }}]}""",
    )

    private fun set(
        category: String,
        month: String,
        amount: Long,
    ) = edit(QueuedEditKind.SET_CATEGORY_AMOUNT, category, """{"month":"$month","amountMinor":$amount}""")

    private fun hold(amount: Long) = edit(QueuedEditKind.HOLD_BUDGET_NEXT_MONTH, "hold", """{"month":"2026-12","amountMinor":$amount}""")

    private fun disableAutoHold(month: String) = edit(QueuedEditKind.RESET_INCOME_CARRYOVER, month, """{"month":"$month"}""")

    private fun record(
        id: String,
        json: String,
    ) = BudgetRecordEntity("budget", "budget-month", id, json, "r", null, false, false, "g", null, null, null, null, null, null)

    private val november =
        record(
            "2026-11",
            """{"month":"2026-11","toBudget":10000,"forNextMonth":0,"heldByHand":0,"categoryGroups":[""" +
                """{"id":"bills","is_income":false,"categories":[""" +
                """{"id":"rent","budgeted":40000,"spent":-40000,"balance":0,"carryover":false},""" +
                """{"id":"coffee","budgeted":2000,"spent":-1000,"balance":1000,"carryover":false}]}]}""",
        )

    private val december =
        payload(
            """{"month":"2026-12","toBudget":5000,"forNextMonth":0,"heldByHand":0,"totalBudgeted":-45000,"totalBalance":26000,""" +
                """"categoryGroups":[{"id":"bills","is_income":false,"categories":[""" +
                """{"id":"rent","budgeted":40000,"spent":-18000,"balance":22000,"carryover":false},""" +
                """{"id":"coffee","budgeted":5000,"spent":-2000,"balance":4000,"carryover":false}]}]}""",
        )

    private val january =
        payload(
            """{"month":"2027-01","toBudget":1000,"forNextMonth":0,"heldByHand":0,"totalBudgeted":0,"totalBalance":26000,""" +
                """"categoryGroups":[{"id":"bills","is_income":false,"categories":[""" +
                """{"id":"rent","budgeted":0,"spent":0,"balance":22000,"carryover":false},""" +
                """{"id":"coffee","budgeted":0,"spent":0,"balance":4000,"carryover":false}]}]}""",
        )

    private val automatic =
        payload(
            """{"month":"2026-12","toBudget":50000,"forNextMonth":300000,"heldByHand":0,"categoryGroups":[""" +
                """{"id":"income","is_income":true,"categories":[""" +
                """{"id":"salary","is_income":true,"received":300000,"carryover":true},""" +
                """{"id":"bonus","is_income":true,"received":700,"carryover":false}]}]}""",
        )
}
