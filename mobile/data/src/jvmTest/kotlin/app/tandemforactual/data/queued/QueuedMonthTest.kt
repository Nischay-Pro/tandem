package app.tandemforactual.data.queued

import app.tandemforactual.data.database.BudgetRecordEntity
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

/** Months with queued edits, each figure worked by hand from Actual's envelope and tracking sheets. */
class QueuedMonthTest {
    @Test
    fun aHoldQueuedBeforeAnEarlierMonthsEditIsCappedByToBudgetAsItWasThen() {
        val month = december.withQueuedEdits("2026-12", listOf(hold("2026-12", 4_000), set("coffee", "2026-11", 5_000)), listOf(november))

        assertEquals(-2_000L, month.number("toBudget"))
        assertEquals(47_000L, month.number("incomeAvailable"))
        assertEquals(4_000L, month.number("forNextMonth"))
        assertEquals(4_000L, month.number("heldByHand"))
        assertEquals(0L, month.number("lastMonthOverspent"))
        assertEquals(29_000L, month.number("totalBalance"))
        assertEquals(7_000L, month.category("coffee").number("balance"))
    }

    @Test
    fun aHoldQueuedAfterAnEarlierMonthsEditHoldsOnlyWhatIsLeft() {
        val month = december.withQueuedEdits("2026-12", listOf(set("coffee", "2026-11", 5_000), hold("2026-12", 4_000)), listOf(november))

        assertEquals(0L, month.number("toBudget"))
        assertEquals(2_000L, month.number("forNextMonth"))
        assertEquals(2_000L, month.number("heldByHand"))
    }

    @Test
    fun aMoveOutOfToBudgetIsCappedByTheEditsQueuedBeforeIt() {
        val capped = december.withQueuedEdits("2026-12", listOf(set("coffee", "2026-12", 8_000), fromToBudget("rent", 4_000)), emptyList())
        val first = december.withQueuedEdits("2026-12", listOf(fromToBudget("rent", 4_000), set("coffee", "2026-12", 8_000)), emptyList())

        assertEquals(listOf(0L, -50_000L, 31_000L), capped.totals())
        assertEquals(42_000L, capped.category("rent").number("budgeted"))
        assertEquals(24_000L, capped.category("rent").number("balance"))
        assertEquals(listOf(-2_000L, -52_000L, 33_000L), first.totals())
        assertEquals(44_000L, first.category("rent").number("budgeted"))
    }

    @Test
    fun movesTemplatesAndUndoneMovesReplayInQueueOrder() {
        val undo =
            """{"month":"2026-12","fromCategoryId":"coffee","toCategoryId":"rent","amountMinor":500,"assignments":[""" +
                """{"categoryId":"coffee","amountMinor":6500},{"categoryId":"rent","amountMinor":39500}]}"""
        val edits =
            listOf(
                edit(QueuedEditKind.SET_CATEGORY_AMOUNT, "coffee", """{"month":"2026-12"}"""),
                edit(QueuedEditKind.SET_CATEGORY_AMOUNT, "coffee"),
                edit(QueuedEditKind.SET_CATEGORY_AMOUNT, "coffee", """{"amountMinor":5}"""),
                edit(QueuedEditKind.RESTORE_CATEGORY, "coffee", """{"month":"2026-12"}"""),
                edit(QueuedEditKind.SET_CATEGORY_CARRYOVER, "coffee", """{"month":"2026-12"}"""),
                move("rent", "coffee", 1_000),
                edit(QueuedEditKind.MOVE_BUDGET_MONEY, "move", """{"month":"2026-12","fromCategoryId":"rent","amountMinor":5}"""),
                edit(QueuedEditKind.MOVE_BUDGET_MONEY, "move", """{"month":"2026-12","fromCategoryId":"rent","toCategoryId":"coffee"}"""),
                edit(
                    QueuedEditKind.APPLY_BUDGET_TEMPLATE,
                    "template",
                    """{"month":"2026-12","assignments":[{"categoryId":"coffee","amountMinor":7000}]}""",
                ),
                edit(QueuedEditKind.MOVE_BUDGET_MONEY, "undo", undo),
                hold("2027-01", 1_000),
            )
        val month = december.withQueuedEdits("2026-12", edits, emptyList())

        assertEquals(listOf(4_000L, -46_000L, 27_000L), month.totals())
        assertEquals(39_500L, month.category("rent").number("budgeted"))
        assertEquals(6_500L, month.category("coffee").number("budgeted"))
        assertEquals(0L, month.number("forNextMonth"))
    }

    @Test
    fun aBudgetQueuedForACategoryStillBeingCreatedComesOutOfLaterMonths() {
        val month = december.withQueuedEdits("2026-12", listOf(set("new", "2026-11", 1_000)), listOf(november))

        assertEquals(4_000L, month.number("toBudget"))
        assertEquals(49_000L, month.number("incomeAvailable"))

        val queued = listOf(set("new", "2026-12", 1_000), set("gone", "2026-12", 500), delete("gone", null))
        val shown = december.withQueuedEdits("2026-12", queued, emptyList())
        assertEquals(listOf(4_000L, -46_000L, 27_000L), shown.totals())
    }

    @Test
    fun aCategoryDeletedIntoOneStillBeingCreatedLeavesToBudget() {
        val moved = december.withQueuedEdits("2026-12", listOf(delete("coffee", "new")), emptyList())
        val raised = december.withQueuedEdits("2026-12", listOf(delete("coffee", "new"), set("new", "2026-12", 6_000)), emptyList())

        assertEquals(listOf(5_000L, -45_000L, 26_000L), moved.totals())
        assertNull(moved.categoryOrNull("coffee"))
        assertEquals(listOf(4_000L, -46_000L, 27_000L), raised.totals())
    }

    @Test
    fun anAutomaticHoldShowsWhatIncomeHolds() {
        assertSame(automatic, automatic.withQueuedEdits("2026-12", emptyList(), emptyList()))

        val off = automatic.withQueuedEdits("2026-12", listOf(rollover("salary", "2026-12", false)), emptyList())
        assertEquals(listOf(350_000L, 0L, 0L), off.held())
        assertEquals(false, off.category("salary")["carryover"]?.jsonPrimitive?.booleanOrNull)
        assertEquals(300_000L, off.category("salary").number("received"))
    }

    @Test
    fun aHoldByHandReplacesTheAutomaticHoldUntilItIsReset() {
        val held = automatic.withQueuedEdits("2026-12", listOf(hold("2026-12", 20_000)), emptyList())
        val reset = automatic.withQueuedEdits("2026-12", listOf(hold("2026-12", 20_000), reset("2026-12")), emptyList())

        assertEquals(listOf(330_000L, 20_000L, 20_000L), held.held())
        assertEquals(listOf(50_000L, 300_000L, 0L), reset.held())
    }

    @Test
    fun aDeletedIncomeCategoryHoldsWhereItsTransactionsGo() {
        val toBonus = delete("salary", "bonus")
        val moved = automatic.withQueuedEdits("2026-12", listOf(toBonus), emptyList())
        val stillHeld = automatic.withQueuedEdits("2026-12", listOf(toBonus, rollover("bonus", "2026-12", true)), emptyList())

        assertEquals(listOf(350_000L, 0L, 0L), moved.held())
        assertEquals(300_000L, moved.category("bonus").number("received"))
        assertNull(moved.categoryOrNull("salary"))
        assertEquals(listOf(50_000L, 300_000L, 0L), stillHeld.held())
    }

    @Test
    fun turningOnAnIncomeHoldReleasesThatMonthsHoldByHand() {
        val month = december.withQueuedEdits("2026-12", listOf(hold("2026-12", 2_000), rollover("salary", "2026-12", true)), emptyList())

        assertEquals(listOf(-35_000L, 40_000L, 0L), month.held())
        assertEquals(true, month.category("salary")["carryover"]?.jsonPrimitive?.booleanOrNull)
    }

    @Test
    fun aBudgetRaisedLastMonthCarriesIntoThisMonthAndToBudget() {
        val broken = record("2026-10", "not json")
        val later = record("2027-01", "{}")
        val month = carryDecember.withQueuedEdits("2026-12", listOf(set("coffee", "2026-11", 5_000)), listOf(later, carryNovember, broken))

        assertEquals(2_918L, month.category("coffee").number("balance"))
        assertEquals(3_000L, month.number("toBudget"))
        assertEquals(0L, month.number("lastMonthOverspent"))
        assertEquals(46_000L, month.number("incomeAvailable"))
        assertEquals(37_082L, month.number("totalBalance"))
        assertEquals(-27_000L, month.number("totalBudgeted"))
        assertNull(month["forNextMonth"])
    }

    @Test
    fun deletesWithoutATransferLeaveEveryTotal() {
        val income = carryDecember.withQueuedEdits("2026-12", listOf(delete("salary", null)), emptyList())
        val group = carryDecember.withQueuedEdits("2026-12", listOf(edit(QueuedEditKind.DELETE_CATEGORY_GROUP, "bills")), emptyList())

        assertEquals(0L, income.number("totalIncome"))
        assertEquals(-45_000L, income.number("toBudget"))
        assertEquals(0L, income.number("incomeAvailable"))
        assertNull(income.categoryOrNull("salary"))
        assertEquals(28_000L, group.number("toBudget"))
        assertEquals(-4_000L, group.number("totalBudgeted"))
        assertEquals(-3_082L, group.number("totalSpent"))
        assertEquals(918L, group.number("totalBalance"))
    }

    @Test
    fun aTrackingBudgetCountsOnlyShownCategories() {
        val deletes = listOf(delete("utilities", null), delete("bonus", null), set("secret", "2026-12", 900))
        val month = trackingDecember.withQueuedEdits("2026-12", deletes, emptyList())

        assertEquals(9_000L, month.number("totalBudgeted"))
        assertEquals(-6_587L, month.number("totalBalance"))
        assertEquals(4_000L, month.number("totalIncome"))
        assertNull(month.number("toBudget"))
        assertEquals(900L, month.category("secret").number("assigned"))
    }

    @Test
    fun aTrackingBudgetCarriesEarlierBudgetsOnlyIntoCategoriesThatRollOver() {
        val edits = listOf(set("utilities", "2026-11", 7_000), set("coffee", "2026-11", 5_000))
        val month = trackingDecember.withQueuedEdits("2026-12", edits, listOf(trackingNovember))

        assertEquals(4_587L, month.category("utilities").number("balance"))
        assertEquals(918L, month.category("coffee").number("balance"))
        assertEquals(-2_000L, month.number("totalBalance"))
        assertEquals(27_000L, month.number("totalBudgeted"))
    }

    private fun JsonObject.number(key: String) = this[key]?.jsonPrimitive?.longOrNull

    private fun JsonObject.totals() = listOf(number("toBudget"), number("totalBudgeted"), number("totalBalance"))

    private fun JsonObject.held() = listOf(number("toBudget"), number("forNextMonth"), number("heldByHand"))

    private fun JsonObject.categoryOrNull(id: String) =
        objects("categoryGroups").flatMap { it.objects("categories") }.firstOrNull { it.text("id") == id }

    private fun JsonObject.category(id: String) = categoryOrNull(id)!!

    private fun set(
        category: String,
        month: String,
        amount: Long,
    ) = edit(QueuedEditKind.SET_CATEGORY_AMOUNT, category, """{"month":"$month","amountMinor":$amount}""")

    private fun hold(
        month: String,
        amount: Long,
    ) = edit(QueuedEditKind.HOLD_BUDGET_NEXT_MONTH, "hold", """{"month":"$month","amountMinor":$amount}""")

    private fun reset(month: String) = edit(QueuedEditKind.RESET_BUDGET_HOLD, "hold", """{"month":"$month"}""")

    private fun rollover(
        category: String,
        month: String,
        enabled: Boolean,
    ) = edit(QueuedEditKind.SET_CATEGORY_CARRYOVER, category, """{"month":"$month","enabled":$enabled}""")

    private fun move(
        from: String,
        to: String,
        amount: Long,
    ) = edit(
        QueuedEditKind.MOVE_BUDGET_MONEY,
        "$from:$to",
        """{"month":"2026-12","fromCategoryId":"$from","toCategoryId":"$to","amountMinor":$amount}""",
    )

    private fun fromToBudget(
        category: String,
        amount: Long,
    ) = move("to-budget", category, amount)

    private fun delete(
        category: String,
        transferTo: String?,
    ) = edit(QueuedEditKind.DELETE_CATEGORY, category, target = transferTo)

    private fun record(
        id: String,
        json: String,
    ) = BudgetRecordEntity("budget", "budget-month", id, json, "r", null, false, false, "g", null, null, null, null, null, null)

    private val november =
        record(
            "2026-11",
            """{"month":"2026-11","toBudget":10000,"forNextMonth":0,"heldByHand":0,"categoryGroups":[""" +
                """{"id":"bills","is_income":false,"categories":[""" +
                """{"id":"rent","budgeted":40000,"spent":-40000,"balance":0,"carryover":false}]},""" +
                """{"id":"food","is_income":false,"categories":[""" +
                """{"id":"coffee","budgeted":2000,"spent":-1000,"balance":1000,"carryover":false}]},""" +
                """{"id":"income","is_income":true,"categories":[""" +
                """{"id":"salary","is_income":true,"received":0,"carryover":false}]}]}""",
        )

    private val december =
        payload(
            """{"month":"2026-12","toBudget":5000,"incomeAvailable":50000,"lastMonthOverspent":0,"forNextMonth":0,""" +
                """"heldByHand":0,"totalBudgeted":-45000,"totalSpent":-20000,"totalBalance":26000,"totalIncome":40000,""" +
                """"categoryGroups":[{"id":"bills","is_income":false,"categories":[""" +
                """{"id":"rent","budgeted":40000,"spent":-18000,"balance":22000,"carryover":false}]},""" +
                """{"id":"food","is_income":false,"categories":[""" +
                """{"id":"coffee","budgeted":5000,"spent":-2000,"balance":4000,"carryover":false}]},""" +
                """{"id":"income","is_income":true,"categories":[""" +
                """{"id":"salary","is_income":true,"received":40000,"carryover":false}]}]}""",
        )

    private val automatic =
        payload(
            """{"month":"2026-12","toBudget":50000,"incomeAvailable":450000,"lastMonthOverspent":0,"forNextMonth":300000,""" +
                """"heldByHand":0,"totalBudgeted":-100000,"totalSpent":-100000,"totalBalance":0,"totalIncome":300000,""" +
                """"categoryGroups":[{"id":"bills","is_income":false,"categories":[""" +
                """{"id":"rent","budgeted":100000,"spent":-100000,"balance":0,"carryover":false}]},""" +
                """{"id":"income","is_income":true,"categories":[""" +
                """{"id":"salary","is_income":true,"received":300000,"carryover":true},""" +
                """{"id":"bonus","is_income":true,"received":0,"carryover":false},{"is_income":true,"received":5}]}]}""",
        )

    private val carryNovember =
        record(
            "2026-11",
            """{"month":"2026-11","toBudget":8000,"categoryGroups":[""" +
                """{"id":"bills","is_income":false,"categories":[""" +
                """{"id":"utilities","budgeted":5000,"spent":-1000,"balance":31577,"carryover":false}]},""" +
                """{"id":"food","is_income":false,"categories":[""" +
                """{"id":"coffee","budgeted":1000,"spent":-3000,"balance":-2000,"carryover":false}]}]}""",
        )

    private val carryDecember =
        payload(
            """{"month":"2026-12","toBudget":5000,"incomeAvailable":50000,"lastMonthOverspent":-2000,"totalBalance":35082,""" +
                """"totalSpent":-23495,"totalBudgeted":-27000,"totalIncome":50000,"categoryGroups":[""" +
                """{"id":"bills","is_income":false,"categories":[""" +
                """{"id":"utilities","budgeted":18000,"spent":-19413,"balance":30164,"carryover":false},""" +
                """{"id":"internet","budgeted":5000,"spent":-1000,"balance":4000,"carryover":false}]},""" +
                """{"id":"food","is_income":false,"categories":[""" +
                """{"id":"coffee","budgeted":4000,"spent":-3082,"balance":918,"carryover":false}]},""" +
                """{"id":"income","is_income":true,"categories":[{"id":"salary","received":50000}]}]}""",
        )

    private val trackingNovember =
        record(
            "2026-11",
            """{"month":"2026-11","toBudget":null,"categoryGroups":[""" +
                """{"id":"bills","is_income":false,"categories":[""" +
                """{"id":"utilities","budgeted":5000,"spent":-1000,"balance":4000,"carryover":true}]},""" +
                """{"id":"food","is_income":false,"categories":[""" +
                """{"id":"coffee","budgeted":1000,"spent":-3000,"balance":-2000,"carryover":false}]}]}""",
        )

    private val trackingDecember =
        payload(
            """{"month":"2026-12","toBudget":null,"totalBudgeted":27000,"totalIncome":4300,"totalBalance":-4000,""" +
                """"categoryGroups":[""" +
                """{"id":"income","is_income":true,"categories":[""" +
                """{"id":"salary","budgeted":5000,"received":4000,"balance":1000},""" +
                """{"id":"bonus","budgeted":1000,"received":300,"balance":700}]},""" +
                """{"id":"bills","is_income":false,"categories":[""" +
                """{"id":"utilities","budgeted":18000,"spent":-19413,"balance":2587,"carryover":false},""" +
                """{"id":"internet","budgeted":5000,"spent":-1000,"balance":4000,"carryover":false},""" +
                """{"id":"secret","assigned":100,"spent":0,"balance":100,"hidden":true},{"name":"no id"}]},""" +
                """{"id":"old","is_income":false,"hidden":true,"categories":[{"id":"gone","budgeted":5,"spent":0,"balance":5}]},""" +
                """{"id":"food","is_income":false,"categories":[""" +
                """{"id":"coffee","budgeted":4000,"spent":-3082,"balance":918,"carryover":false}]}]}""",
        )
}
