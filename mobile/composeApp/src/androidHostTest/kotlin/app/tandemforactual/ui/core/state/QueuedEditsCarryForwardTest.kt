package app.tandemforactual.ui.core.state

import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.ui.core.session.BudgetReorderKind
import app.tandemforactual.ui.core.session.QueuedBudgetReorder
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Queued edits for earlier months flow into later months the way Actual's budget sheet carries them once they sync. */
class QueuedEditsCarryForwardTest {
    @Test
    fun aBudgetRaisedLastMonthCarriesIntoThisMonthAndToBudget() {
        val summary = summary(december, listOf(set("coffee", 5_000, "2026-11")), listOf(november))

        assertEquals(Row(4_000, -3_082, 2_918, true, false), summary.row("coffee"))
        assertEquals(Row(18_000, -19_413, 30_164, false, false), summary.row("utilities"))
        assertEquals(3_000L, summary.toBudgetMinor)
        assertEquals(0L, summary.lastMonthOverspentMinor)
        assertEquals(46_000L, summary.incomeAvailableMinor)
        assertEquals(37_082L, summary.totalBalanceMinor)
        assertEquals(-27_000L, summary.totalBudgetedMinor)
    }

    @Test
    fun aTemplateQueuedTwoMonthsBackCarriesIntoTheMonthAfterNext() {
        val template =
            mutation(
                BudgetReorderKind.APPLY_BUDGET_TEMPLATE,
                "template",
                """{"month":"2026-11","assignments":[{"categoryId":"coffee","amountMinor":5000}]}""",
            )
        val summary = summary(january, listOf(template), listOf(november, december))

        assertEquals(Row(1_000, 0, 3_918, true, false), summary.row("coffee"))
        assertEquals(Row(0, 0, 30_164, false, false), summary.row("utilities"))
        assertEquals(8_000L, summary.toBudgetMinor)
        assertEquals(-3_000L, summary.incomeAvailableMinor)
        assertEquals(0L, summary.lastMonthOverspentMinor)
    }

    @Test
    fun aMoveOutOfLastMonthsToBudgetCoversItsOverspending() {
        val summary = summary(december, listOf(fromToBudget("coffee", 2_000)), listOf(november))

        assertEquals(Row(4_000, -3_082, 918, false, false), summary.row("coffee"))
        assertEquals(5_000L, summary.toBudgetMinor)
        assertEquals(0L, summary.lastMonthOverspentMinor)
        assertEquals(48_000L, summary.incomeAvailableMinor)
    }

    @Test
    fun aHoldLastMonthCapsItsMovesButLeavesThisMonthsToBudget() {
        val hold = mutation(BudgetReorderKind.HOLD_BUDGET_NEXT_MONTH, "hold", """{"month":"2026-11","amountMinor":9000}""")
        val summary = summary(december, listOf(hold, fromToBudget("coffee", 2_000)), listOf(november))

        assertEquals(5_000L, summary.toBudgetMinor)
        assertEquals(-2_000L, summary.lastMonthOverspentMinor)
        assertEquals(50_000L, summary.incomeAvailableMinor)
        assertFalse(summary.heldForNextMonthPending)
    }

    @Test
    fun aTrackingBudgetCarriesEarlierBudgetsOnlyIntoCategoriesThatRollOver() {
        val edits = listOf(set("utilities", 7_000, "2026-11"), set("coffee", 5_000, "2026-11"))
        val summary = summary(trackingDecember, edits, listOf(trackingNovember))

        assertEquals(Row(18_000, -19_413, 4_587, true, false), summary.row("utilities"))
        assertEquals(Row(4_000, -3_082, 918, false, false), summary.row("coffee"))
        assertEquals(-2_000L, summary.totalBalanceMinor)
        assertEquals(27_000L, summary.totalBudgetedMinor)
        assertNull(summary.toBudgetMinor)
    }

    @Test
    fun aRolloverQueuedLastMonthAppliesFromThatMonthOn() {
        val summary = summary(december, listOf(rollover("coffee", "2026-11", true)), listOf(november))

        assertEquals(Row(4_000, -3_082, -1_082, true, true), summary.row("coffee"))
        assertEquals(7_000L, summary.toBudgetMinor)
        assertEquals(0L, summary.lastMonthOverspentMinor)
        assertEquals(50_000L, summary.incomeAvailableMinor)
        assertEquals(33_082L, summary.totalBalanceMinor)
    }

    @Test
    fun aLaterRolloverChangeTakesOverFromItsMonth() {
        val edits = listOf(rollover("coffee", "2026-11", true), rollover("coffee", "2026-12", false))
        val thisMonth = summary(december, edits, listOf(november))
        val nextMonth = summary(january, edits, listOf(november, december))

        assertEquals(Row(4_000, -3_082, -1_082, true, false), thisMonth.row("coffee"))
        assertEquals(Row(1_000, 0, 1_000, true, false), nextMonth.row("coffee"))
        assertEquals(10_918L, nextMonth.toBudgetMinor)
        assertEquals(-1_082L, nextMonth.lastMonthOverspentMinor)
        assertEquals(1_000L, nextMonth.incomeAvailableMinor)
    }

    @Test
    fun aRolloverQueuedForALaterMonthLeavesThisOneAlone() {
        val summary = summary(december, listOf(rollover("coffee", "2027-01", true)), listOf(november))

        assertEquals(Row(4_000, -3_082, 918, false, false), summary.row("coffee"))
        assertEquals(5_000L, summary.toBudgetMinor)
    }

    @Test
    fun anEnvelopeCategoryDeletedWithoutATransferLeavesEveryTotal() {
        val summary = summary(december, listOf(delete("utilities", null)), deleted = setOf("utilities"))

        assertNull(summary.rowOrNull("utilities"))
        assertEquals(Row(4_000, -3_082, 918, false, false), summary.row("coffee"))
        assertEquals(23_000L, summary.toBudgetMinor)
        assertEquals(-9_000L, summary.totalBudgetedMinor)
        assertEquals(-4_082L, summary.totalSpentMinor)
        assertEquals(4_918L, summary.totalBalanceMinor)
        assertEquals(-2_000L, summary.lastMonthOverspentMinor)
        assertEquals(50_000L, summary.incomeAvailableMinor)
    }

    @Test
    fun aDeleteWithoutATransferTakesBackEveryEarlierBudgetAndOverspending() {
        val overspent = month("2026-11", novemberJson.replace(""""balance":31577""", """"balance":-500"""))
        val summary = summary(december, listOf(delete("utilities", null)), listOf(overspent), setOf("utilities"))

        assertEquals(28_500L, summary.toBudgetMinor)
        assertEquals(-1_500L, summary.lastMonthOverspentMinor)
        assertEquals(55_000L, summary.incomeAvailableMinor)
        assertEquals(4_918L, summary.totalBalanceMinor)
    }

    @Test
    fun aGroupDeletedWithoutATransferLeavesEveryTotal() {
        val summary = summary(december, listOf(deleteGroup("bills")))

        assertEquals(listOf("food", "income"), summary.groups.map { it.id })
        assertEquals(28_000L, summary.toBudgetMinor)
        assertEquals(-4_000L, summary.totalBudgetedMinor)
        assertEquals(-3_082L, summary.totalSpentMinor)
        assertEquals(918L, summary.totalBalanceMinor)
    }

    @Test
    fun anIncomeCategoryDeletedWithoutATransferTakesItsIncomeOut() {
        val summary = summary(december, listOf(delete("salary", null)), deleted = setOf("salary"))

        assertEquals(0L, summary.totalIncomeMinor)
        assertEquals(-45_000L, summary.toBudgetMinor)
        assertEquals(0L, summary.incomeAvailableMinor)
    }

    @Test
    fun aTrackingBudgetDropsCategoriesDeletedWithoutATransfer() {
        val deletes = listOf(delete("utilities", null), delete("bonus", null))
        val summary = summary(trackingDecember, deletes, deleted = setOf("utilities", "bonus"))

        assertEquals(9_000L, summary.totalBudgetedMinor)
        assertEquals(-6_587L, summary.totalBalanceMinor)
        assertEquals(4_000L, summary.totalIncomeMinor)
        assertNull(summary.toBudgetMinor)
    }

    @Test
    fun aMonthWithoutTheTransferCategoryStillMovesTheBudgetIntoIt() {
        val withoutCoffee =
            month(
                "2026-11",
                """{"month":"2026-11","toBudget":8000,"categoryGroups":[{"id":"bills","is_income":false,"categories":[""" +
                    """{"id":"utilities","budgeted":5000,"spent":-1000,"balance":31577,"carryover":false}]}]}""",
            )
        val summary = summary(december, listOf(delete("utilities", "coffee")), listOf(withoutCoffee), setOf("utilities"))

        assertEquals(Row(22_000, -22_495, 31_082, true, false), summary.row("coffee"))
        assertEquals(5_000L, summary.toBudgetMinor)
        assertEquals(-2_000L, summary.lastMonthOverspentMinor)
        assertEquals(50_000L, summary.incomeAvailableMinor)
    }

    @Test
    fun theWalkStartsOnlyWhereAQueuedEditReachesTheShownMonth() {
        val hold = mutation(BudgetReorderKind.HOLD_BUDGET_NEXT_MONTH, "hold", """{"month":"2026-10","amountMinor":100}""")
        val noMonth = mutation(BudgetReorderKind.SET_CATEGORY_AMOUNT, "coffee", null)

        assertNull(monthWalkStart(emptyList(), "2026-12"))
        assertNull(monthWalkStart(listOf(set("coffee", 1, "2026-12"), set("coffee", 1, "2027-01"), hold, noMonth), "2026-12"))
        assertEquals("2026-10", monthWalkStart(listOf(set("coffee", 1, "2026-11"), rollover("coffee", "2026-10", true)), "2026-12"))
        assertEquals("", monthWalkStart(listOf(set("coffee", 1, "2026-12"), delete("utilities", null)), "2026-12"))
        assertEquals(listOf("2026-12"), walkMonths(listOf(november), "2026-12", december.recordBody()!!, emptyList()).map { it.first })
    }

    @Test
    fun aCategoryDeletedIntoOneStillBeingCreatedLeavesToBudget() {
        val moved = summary(december, listOf(delete("coffee", "snacks")), deleted = setOf("coffee"), pending = listOf(snacks))
        val raised =
            summary(
                december,
                listOf(delete("coffee", "snacks"), set("snacks", 5_000, "2026-12")),
                deleted = setOf("coffee"),
                pending = listOf(snacks),
            )

        assertEquals(Row(4_000, -3_082, 918, true, false), moved.row("snacks"))
        assertEquals(5_000L, moved.toBudgetMinor)
        assertEquals(-27_000L, moved.totalBudgetedMinor)
        assertEquals(35_082L, moved.totalBalanceMinor)
        assertEquals(Row(5_000, -3_082, 1_918, true, false), raised.row("snacks"))
        assertEquals(4_000L, raised.toBudgetMinor)
    }

    @Test
    fun theHoldShowsWhatIncomeCategoriesHoldAutomatically() {
        val synced = summary(automaticHold, emptyList())
        val off = summary(automaticHold, listOf(rollover("salary", "2026-12", false)))

        assertEquals(300_000L, synced.heldForNextMonthMinor)
        assertEquals(0L, synced.heldByHandMinor)
        assertFalse(synced.heldForNextMonthPending)
        assertEquals(0L, off.heldForNextMonthMinor)
        assertEquals(350_000L, off.toBudgetMinor)
        assertTrue(off.heldForNextMonthPending)
    }

    private data class Row(
        val assigned: Long,
        val activity: Long,
        val balance: Long,
        val pending: Boolean,
        val carryover: Boolean,
    )

    private fun LiveBudgetMonthSummary.rowOrNull(id: String) =
        groups
            .flatMap { it.categories }
            .firstOrNull { it.id == id }
            ?.let { Row(it.assignedMinor, it.activityMinor, it.balanceMinor, it.pendingChanges, it.carryover) }

    private fun LiveBudgetMonthSummary.row(id: String) = rowOrNull(id)!!

    private fun summary(
        month: BudgetRecordEntity,
        mutations: List<QueuedBudgetReorder>,
        history: List<BudgetRecordEntity> = emptyList(),
        deleted: Set<String> = emptySet(),
        pending: List<PendingCategorySummary> = emptyList(),
    ) = liveBudgetMonthSummary(
        month,
        emptyList(),
        emptyList(),
        deletedCategoryIds = deleted,
        pendingCategories = pending,
        pendingBudgetMutations = mutations,
        monthHistory = history + month,
    )!!

    private fun set(
        category: String,
        amount: Long,
        month: String,
    ) = mutation(BudgetReorderKind.SET_CATEGORY_AMOUNT, category, """{"month":"$month","amountMinor":$amount}""")

    private fun fromToBudget(
        category: String,
        amount: Long,
    ) = mutation(
        BudgetReorderKind.MOVE_BUDGET_MONEY,
        "to-budget:$category",
        """{"month":"2026-11","fromCategoryId":"to-budget","toCategoryId":"$category","amountMinor":$amount}""",
    )

    private fun rollover(
        category: String,
        month: String,
        enabled: Boolean,
    ) = mutation(BudgetReorderKind.SET_CATEGORY_CARRYOVER, category, """{"month":"$month","enabled":$enabled}""")

    private fun delete(
        category: String,
        transferTo: String?,
    ) = mutation(BudgetReorderKind.DELETE_CATEGORY, category, null, transferTo)

    private fun deleteGroup(group: String) = mutation(BudgetReorderKind.DELETE_CATEGORY_GROUP, group, null)

    private fun mutation(
        kind: BudgetReorderKind,
        itemId: String,
        payload: String?,
        targetId: String? = null,
    ) = QueuedBudgetReorder(
        budgetId = "budget",
        scopeId = "budget-2026-12",
        kind = kind,
        itemId = itemId,
        targetId = targetId,
        desiredOrder = emptyList(),
        encryptionPassword = null,
        payloadJson = payload,
    )

    private fun month(
        id: String,
        json: String,
    ) = record(type = "budget-month", id = id, json = json)

    private val novemberJson =
        """{"month":"2026-11","toBudget":8000,"categoryGroups":[""" +
            """{"id":"bills","is_income":false,"categories":[""" +
            """{"id":"utilities","budgeted":5000,"spent":-1000,"balance":31577,"carryover":false}]},""" +
            """{"id":"food","is_income":false,"categories":[""" +
            """{"id":"coffee","budgeted":1000,"spent":-3000,"balance":-2000,"carryover":false}]}]}"""

    private val november = month("2026-11", novemberJson)

    private val december =
        month(
            "2026-12",
            """{"month":"2026-12","toBudget":5000,"incomeAvailable":50000,"lastMonthOverspent":-2000,"totalBalance":35082,""" +
                """"totalSpent":-23495,"totalBudgeted":-27000,"totalIncome":50000,"categoryGroups":[""" +
                """{"id":"bills","is_income":false,"categories":[""" +
                """{"id":"utilities","budgeted":18000,"spent":-19413,"balance":30164,"carryover":false},""" +
                """{"id":"internet","budgeted":5000,"spent":-1000,"balance":4000,"carryover":false}]},""" +
                """{"id":"food","is_income":false,"categories":[""" +
                """{"id":"coffee","budgeted":4000,"spent":-3082,"balance":918,"carryover":false}]},""" +
                """{"id":"income","is_income":true,"categories":[{"id":"salary","received":50000}]}]}""",
        )

    private val snacks =
        PendingCategorySummary(
            groupId = "food",
            category =
                LiveCategorySummary(
                    id = "snacks",
                    name = "Snacks",
                    assignedMinor = 0,
                    activityMinor = 0,
                    balanceMinor = 0,
                    pendingChanges = true,
                ),
        )

    private val automaticHold =
        month(
            "2026-12",
            """{"month":"2026-12","toBudget":50000,"incomeAvailable":450000,"forNextMonth":300000,"heldByHand":0,""" +
                """"categoryGroups":[{"id":"bills","is_income":false,"categories":[""" +
                """{"id":"rent","budgeted":100000,"spent":-100000,"balance":0,"carryover":false}]},""" +
                """{"id":"income","is_income":true,"categories":[""" +
                """{"id":"salary","is_income":true,"received":300000,"carryover":true}]}]}""",
        )

    private val january =
        month(
            "2027-01",
            """{"month":"2027-01","toBudget":10000,"incomeAvailable":-1000,"lastMonthOverspent":0,"categoryGroups":[""" +
                """{"id":"bills","is_income":false,"categories":[""" +
                """{"id":"utilities","budgeted":0,"spent":0,"balance":30164,"carryover":false}]},""" +
                """{"id":"food","is_income":false,"categories":[""" +
                """{"id":"coffee","budgeted":1000,"spent":0,"balance":1918,"carryover":false}]}]}""",
        )

    private val trackingNovember =
        month(
            "2026-11",
            """{"month":"2026-11","toBudget":null,"categoryGroups":[""" +
                """{"id":"bills","is_income":false,"categories":[""" +
                """{"id":"utilities","budgeted":5000,"spent":-1000,"balance":4000,"carryover":true}]},""" +
                """{"id":"food","is_income":false,"categories":[""" +
                """{"id":"coffee","budgeted":1000,"spent":-3000,"balance":-2000,"carryover":false}]}]}""",
        )

    private val trackingDecember =
        month(
            "2026-12",
            """{"month":"2026-12","toBudget":null,"totalBudgeted":27000,"totalIncome":4300,"totalBalance":-4000,""" +
                """"categoryGroups":[""" +
                """{"id":"income","is_income":true,"categories":[""" +
                """{"id":"salary","budgeted":5000,"received":4000,"balance":1000},""" +
                """{"id":"bonus","budgeted":1000,"received":300,"balance":700}]},""" +
                """{"id":"bills","is_income":false,"categories":[""" +
                """{"id":"utilities","budgeted":18000,"spent":-19413,"balance":2587,"carryover":false},""" +
                """{"id":"internet","budgeted":5000,"spent":-1000,"balance":4000,"carryover":false}]},""" +
                """{"id":"food","is_income":false,"categories":[""" +
                """{"id":"coffee","budgeted":4000,"spent":-3082,"balance":918,"carryover":false}]}]}""",
        )
}
