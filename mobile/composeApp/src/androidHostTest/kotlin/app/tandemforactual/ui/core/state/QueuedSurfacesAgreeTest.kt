package app.tandemforactual.ui.core.state

import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.data.queued.queuedBudgetEdit
import app.tandemforactual.data.queued.withQueuedEdits
import app.tandemforactual.ui.core.session.BudgetReorderKind
import app.tandemforactual.ui.core.session.BudgetReorderQueueState
import app.tandemforactual.ui.core.session.QueuedBudgetReorder
import app.tandemforactual.ui.core.session.categoryGroupIdOverridesFor
import app.tandemforactual.ui.core.session.categoryGroupVisibilityOverridesFor
import app.tandemforactual.ui.core.session.categoryVisibilityOverridesFor
import app.tandemforactual.ui.core.session.deletedCategoryIdsFor
import app.tandemforactual.ui.core.session.encodeBudgetReorderQueue
import app.tandemforactual.ui.core.session.enqueue
import app.tandemforactual.ui.core.session.pendingCategoryCreatesFor
import app.tandemforactual.ui.core.session.pendingCategoryGroupCreatesFor
import kotlin.test.Test
import kotlin.test.assertEquals

/** The budget screen and sheets, and the saved queue widgets and watches read, show the same totals for the same queue. */
class QueuedSurfacesAgreeTest {
    @Test
    fun aCopyAndAHoldAgree() {
        val edits =
            listOf(
                edit(BudgetReorderKind.SET_CATEGORY_AMOUNT, "coffee", """{"month":"2026-11","amountMinor":3000}"""),
                edit(BudgetReorderKind.COPY_BUDGET_MONTH, "2026-12", """{"month":"2026-12","categoryIds":["rent","coffee"]}"""),
                edit(BudgetReorderKind.HOLD_BUDGET_NEXT_MONTH, "2026-12", """{"month":"2026-12","amountMinor":7000}"""),
            )

        assertAgree(listOf(0, -43_000, -20_000, 25_000, 6_000), envelopeDecember, edits)
    }

    @Test
    fun aBudgetInAGroupHiddenAfterwardsStillComesOutOfToBudget() {
        val edits =
            listOf(
                edit(BudgetReorderKind.SET_CATEGORY_AMOUNT, "coffee", """{"month":"2026-12","amountMinor":8000}"""),
                edit(BudgetReorderKind.HIDE_CATEGORY_GROUP, "food"),
            )

        assertAgree(listOf(2_000, -48_000, -20_000, 29_000, 0), envelopeDecember, edits)
    }

    @Test
    fun hidingAGroupOrACategoryChangesNothingInAnEnvelopeBudget() {
        val unchanged = listOf<Long?>(5_000, -45_000, -20_000, 26_000, 0)

        assertAgree(unchanged, envelopeDecember, listOf(edit(BudgetReorderKind.HIDE_CATEGORY_GROUP, "food")))
        assertAgree(unchanged, envelopeDecember, listOf(edit(BudgetReorderKind.HIDE_CATEGORY, "coffee")))
    }

    @Test
    fun hidingAGroupOrACategoryTakesItOutOfATrackingBudgetAndShowingBringsItBack() {
        assertAgree(
            listOf(null, 24_000, -10_000, 14_000, null),
            trackingDecember,
            listOf(edit(BudgetReorderKind.HIDE_CATEGORY_GROUP, "food")),
        )
        assertAgree(listOf(null, 24_000, -10_000, 14_000, null), trackingDecember, listOf(edit(BudgetReorderKind.HIDE_CATEGORY, "coffee")))
        assertAgree(
            listOf(null, 31_500, -12_500, 19_000, null),
            trackingDecember,
            listOf(edit(BudgetReorderKind.SHOW_CATEGORY_GROUP, "old")),
        )
        val hideThenShow = listOf(edit(BudgetReorderKind.HIDE_CATEGORY, "coffee"), edit(BudgetReorderKind.SHOW_CATEGORY, "coffee"))
        assertAgree(listOf(null, 30_000, -12_000, 18_000, null), trackingDecember, hideThenShow)
    }

    @Test
    fun trackingTotalsFollowMovesInAndOutOfAHiddenGroup() {
        assertAgree(listOf(null, 31_500, -12_500, 19_000, null), trackingDecember, listOf(move("gym", "food")))
        assertAgree(listOf(null, 26_000, -11_000, 15_000, null), trackingDecember, listOf(move("water", "old")))
    }

    @Test
    fun trackingTotalsCountNewCategoriesAndWhatIsDeletedIntoThem() {
        val snacks = edit(BudgetReorderKind.CREATE_CATEGORY, "snacks", group = "food", name = "Snacks")
        val delete = edit(BudgetReorderKind.DELETE_CATEGORY, "coffee").copy(targetId = "snacks")
        val budget = edit(BudgetReorderKind.SET_CATEGORY_AMOUNT, "snacks", """{"month":"2026-12","amountMinor":7000}""")

        assertAgree(listOf(null, 37_000, -12_000, 25_000, null), trackingDecember, listOf(snacks, budget))
        assertAgree(listOf(null, 30_000, -12_000, 18_000, null), trackingDecember, listOf(snacks, delete))
        assertAgree(listOf(null, 31_000, -12_000, 19_000, null), trackingDecember, listOf(snacks, delete, budget))
    }

    @Test
    fun trackingTotalsCountANewGroupAndWhatMovesIntoIt() {
        val edits =
            listOf(
                edit(BudgetReorderKind.CREATE_CATEGORY_GROUP, "home", name = "Home"),
                move("water", "home"),
                edit(BudgetReorderKind.CREATE_CATEGORY, "soap", group = "home", name = "Soap"),
                edit(BudgetReorderKind.SET_CATEGORY_AMOUNT, "soap", """{"month":"2026-12","amountMinor":500}"""),
            )

        assertAgree(listOf(null, 30_500, -12_000, 18_500, null), trackingDecember, edits)
    }

    private fun assertAgree(
        expected: List<Long?>,
        month: BudgetRecordEntity,
        edits: List<QueuedBudgetReorder>,
    ) {
        assertEquals(expected, screenTotals(month, edits), "budget screen")
        assertEquals(expected, savedTotals(month, edits), "widgets and watch")
    }

    /** To budget, budgeted, spent, balance and held, as the budget screen shows them. */
    private fun screenTotals(
        month: BudgetRecordEntity,
        edits: List<QueuedBudgetReorder>,
    ): List<Long?> {
        val queue = edits.fold(BudgetReorderQueueState()) { state, move -> state.enqueue(move) }
        val summary =
            liveBudgetMonthSummary(
                month,
                listOf("rent", "water", "coffee", "gym").map { record(type = "category", id = it, name = it) },
                emptyList(),
                categoryVisibilityOverrides = queue.categoryVisibilityOverridesFor("budget"),
                categoryGroupIdOverrides = queue.categoryGroupIdOverridesFor("budget"),
                categoryGroupVisibilityOverrides = queue.categoryGroupVisibilityOverridesFor("budget"),
                deletedCategoryIds = queue.deletedCategoryIdsFor("budget"),
                pendingCategoryGroups = queue.pendingCategoryGroupCreatesFor("budget"),
                pendingCategories = queue.pendingCategoryCreatesFor("budget"),
                pendingBudgetMutations = queue.moves,
                monthHistory = listOf(november, month),
            )!!
        return listOf(
            summary.toBudgetMinor,
            summary.totalBudgetedMinor,
            summary.totalSpentMinor,
            summary.totalBalanceMinor,
            summary.heldForNextMonthMinor,
        )
    }

    /** The same from the queue as it's saved, as widgets and watches read it. */
    private fun savedTotals(
        month: BudgetRecordEntity,
        edits: List<QueuedBudgetReorder>,
    ): List<Long?> {
        val saved =
            edits.mapNotNull { move ->
                queuedBudgetEdit(move.operationId, encodeBudgetReorderQueue(BudgetReorderQueueState(moves = listOf(move))))
            }
        val body = month.recordBody()!!.withQueuedEdits("2026-12", saved, listOf(november, month))
        return listOf("toBudget", "totalBudgeted", "totalSpent", "totalBalance", "forNextMonth").map { body.longValue(it) }
    }

    private fun move(
        category: String,
        group: String,
    ) = edit(BudgetReorderKind.MOVE_CATEGORY_TO_GROUP, category, group = group)

    private fun edit(
        kind: BudgetReorderKind,
        itemId: String,
        payload: String? = null,
        group: String? = null,
        name: String? = null,
    ) = QueuedBudgetReorder(
        budgetId = "budget",
        scopeId = "scope",
        kind = kind,
        itemId = itemId,
        targetId = null,
        desiredOrder = emptyList(),
        encryptionPassword = null,
        parentGroupId = group,
        name = name,
        payloadJson = payload,
    )

    private val november =
        record(
            type = "budget-month",
            id = "2026-11",
            json =
                """{"month":"2026-11","toBudget":10000,"forNextMonth":0,"heldByHand":0,"categoryGroups":[""" +
                    """{"id":"bills","is_income":false,"categories":[""" +
                    """{"id":"rent","budgeted":40000,"spent":-40000,"balance":0,"carryover":false}]},""" +
                    """{"id":"food","is_income":false,"categories":[""" +
                    """{"id":"coffee","budgeted":2000,"spent":-1000,"balance":1000,"carryover":false}]}]}""",
        )

    private val envelopeDecember =
        record(
            type = "budget-month",
            id = "2026-12",
            json =
                """{"month":"2026-12","toBudget":5000,"forNextMonth":0,"heldByHand":0,"totalBudgeted":-45000,""" +
                    """"totalSpent":-20000,"totalBalance":26000,"categoryGroups":[""" +
                    """{"id":"bills","is_income":false,"categories":[""" +
                    """{"id":"rent","budgeted":40000,"spent":-18000,"balance":22000,"carryover":false}]},""" +
                    """{"id":"food","is_income":false,"categories":[""" +
                    """{"id":"coffee","budgeted":5000,"spent":-2000,"balance":4000,"carryover":false}]}]}""",
        )

    private val trackingDecember =
        record(
            type = "budget-month",
            id = "2026-12",
            json =
                """{"month":"2026-12","toBudget":null,"totalBudgeted":30000,"totalSpent":-12000,"totalBalance":18000,""" +
                    """"categoryGroups":[{"id":"bills","is_income":false,"categories":[""" +
                    """{"id":"rent","budgeted":20000,"spent":-9000,"balance":11000},""" +
                    """{"id":"water","budgeted":4000,"spent":-1000,"balance":3000}]},""" +
                    """{"id":"food","is_income":false,"categories":[""" +
                    """{"id":"coffee","budgeted":6000,"spent":-2000,"balance":4000}]},""" +
                    """{"id":"old","is_income":false,"hidden":true,"categories":[""" +
                    """{"id":"gym","budgeted":1500,"spent":-500,"balance":1000}]}]}""",
        )
}
