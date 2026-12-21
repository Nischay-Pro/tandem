package app.tandemforactual.ui.core.state

import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.ui.core.session.BudgetReorderKind
import app.tandemforactual.ui.core.session.QueuedBudgetReorder
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Expected income once queued deletes, group moves and plan edits sync, as Actual's tracking sheet counts them. */
class TrackingIncomePendingEditsTest {
    @Test
    fun aDeletedIncomeCategoryLeavesExpectedIncome() {
        assertEquals(5_000L, expectedIncome(deleted = setOf("bonus"), mutations = listOf(delete("bonus"))))
    }

    @Test
    fun aDeletedIncomeCategoryKeepsItsBudgetFromTheTransferCategoryAndDropsItsPendingPlan() {
        val mutations = listOf(set("bonus", 2_000), delete("bonus", transferTo = "salary"))

        assertEquals(5_000L, expectedIncome(deleted = setOf("bonus"), mutations = mutations))
    }

    @Test
    fun categoriesMovedOutOfTheIncomeGroupOrHiddenStopCounting() {
        assertEquals(1_000L, expectedIncome(groupIds = mapOf("salary" to "home")))
        assertEquals(1_000L, expectedIncome(visibility = mapOf("salary" to true)))
    }

    @Test
    fun aCategoryMovedIntoTheIncomeGroupCountsWithItsPendingPlan() {
        val moved = mapOf("rent" to "income")

        assertEquals(8_500L, expectedIncome(groupIds = moved))
        assertEquals(9_000L, expectedIncome(groupIds = moved, mutations = listOf(set("rent", 3_000))))
        assertEquals(6_000L, expectedIncome(groupIds = moved, visibility = mapOf("rent" to true)))
        assertEquals(6_000L, expectedIncome(groupIds = moved, deleted = setOf("rent"), mutations = listOf(delete("rent"))))
    }

    @Test
    fun aDeletedExpenseCategoryMovesItsBudgetToATransferCategoryThatCountsAsIncome() {
        val moved = mapOf("rent" to "income")
        val deleted = setOf("food", "fuel")
        val deletes = listOf(delete("fuel", transferTo = "food"), delete("food", transferTo = "rent"))

        assertEquals(8_900L, expectedIncome(groupIds = moved, deleted = deleted, mutations = deletes))
        assertEquals(6_000L, expectedIncome(deleted = deleted, mutations = deletes))
    }

    @Test
    fun aPlanSetAfterTheDeleteReplacesTheTransferredBudgetAndAMoveAddsToIt() {
        val moved = mapOf("rent" to "income")
        val delete = delete("food", transferTo = "rent")
        val template =
            mutation(
                BudgetReorderKind.APPLY_BUDGET_TEMPLATE,
                "template",
                """{"month":"2026-11","assignments":[{"categoryId":"rent","amountMinor":3500}]}""",
            )
        val moneyMove =
            mutation(
                BudgetReorderKind.MOVE_BUDGET_MONEY,
                "salary",
                """{"month":"2026-11","fromCategoryId":"salary","toCategoryId":"rent","amountMinor":100}""",
            )

        assertEquals(9_300L, expectedIncome(groupIds = moved, deleted = setOf("food"), mutations = listOf(set("rent", 3_000), delete)))
        assertEquals(10_000L, expectedIncome(groupIds = moved, deleted = setOf("food"), mutations = listOf(delete, set("rent", 4_000))))
        assertEquals(9_500L, expectedIncome(groupIds = moved, deleted = setOf("food"), mutations = listOf(delete, template)))
        assertEquals(8_800L, expectedIncome(groupIds = moved, deleted = setOf("food"), mutations = listOf(delete, moneyMove)))
    }

    @Test
    fun aCategoryCreatedInTheIncomeGroupCountsItsPendingPlan() {
        assertEquals(6_700L, expectedIncome(pending = listOf(tips), mutations = listOf(set("tips", 700))))
        assertEquals(6_000L, expectedIncome(pending = listOf(tips), visibility = mapOf("tips" to true)))
        assertEquals(6_000L, expectedIncome(pending = listOf(tips.copy(groupId = "home"))))
        assertEquals(6_000L, expectedIncome(pending = listOf(tips.copy(category = tips.category.copy(id = "salary")))))
    }

    @Test
    fun aDeletedNewIncomeCategoryMovesNothingToItsTransferCategory() {
        val mutations = listOf(set("tips", 700), delete("tips", transferTo = "salary"))

        assertEquals(6_000L, expectedIncome(pending = listOf(tips), deleted = setOf("tips"), mutations = mutations))
    }

    @Test
    fun aDeletedGroupMovesEveryBudgetAndTheNextIncomeGroupTakesOver() {
        val income = { mutations: List<QueuedBudgetReorder> -> expectedIncome(mutations = mutations, month = twoIncomeGroups) }

        assertEquals(7_000L, income(listOf(deleteGroup("income", "freelance"))))
        assertEquals(1_000L, income(listOf(deleteGroup("income", null))))
        assertEquals(6_000L, income(listOf(delete("bonus"), deleteGroup("income", "freelance"))))
        assertEquals(7_000L, income(listOf(deleteGroup("gigs", "salary"))))
        assertEquals(6_000L, income(listOf(deleteGroup("gigs", null))))
        assertEquals(6_000L, income(listOf(delete("freelance", transferTo = "salary"))))
    }

    @Test
    fun aRestoreQueuedBehindTheDeleteTakesBackItsTransferAndExpectedIncome() {
        val moved = mapOf("rent" to "income")
        val delete = delete("food", transferTo = "rent")
        val restore = mutation(BudgetReorderKind.RESTORE_CATEGORY, "food", null)

        assertEquals(8_800L, expectedIncome(groupIds = moved, deleted = setOf("food"), mutations = listOf(delete)))
        assertEquals(8_500L, expectedIncome(groupIds = moved, mutations = listOf(delete, restore)))
        assertEquals(8_500L, expectedIncome(groupIds = moved, mutations = listOf(restore)))
        val bonusRestore = mutation(BudgetReorderKind.RESTORE_CATEGORY, "bonus", null)
        assertEquals(6_000L, expectedIncome(mutations = listOf(delete("bonus"), bonusRestore)))
        val again = delete("food", transferTo = "rent")
        assertEquals(8_800L, expectedIncome(groupIds = moved, deleted = setOf("food"), mutations = listOf(delete, restore, again)))
    }

    @Test
    fun anIncomeGroupWithoutAnIdHasNoBudgetedIncomeTotal() {
        val month =
            record(
                type = "budget-month",
                id = "2026-11",
                json = """{"month":"2026-11","categoryGroups":[{"is_income":true,"budgeted":1}]}""",
            )

        assertNull(liveBudgetMonthSummary(month, emptyList(), emptyList())?.totalBudgetIncomeMinor)
    }

    private val tips =
        PendingCategorySummary(
            groupId = "income",
            category = LiveCategorySummary(id = "tips", name = "Tips", assignedMinor = 0, activityMinor = 0, balanceMinor = 0),
        )

    private fun expectedIncome(
        deleted: Set<String> = emptySet(),
        groupIds: Map<String, String> = emptyMap(),
        visibility: Map<String, Boolean> = emptyMap(),
        pending: List<PendingCategorySummary> = emptyList(),
        mutations: List<QueuedBudgetReorder> = emptyList(),
        month: BudgetRecordEntity = this.month,
    ): Long? {
        val summary =
            liveBudgetMonthSummary(
                month,
                emptyList(),
                emptyList(),
                categoryVisibilityOverrides = visibility,
                categoryGroupIdOverrides = groupIds,
                deletedCategoryIds = deleted,
                pendingCategories = pending,
                pendingBudgetMutations = mutations,
            )
        return summary?.let { trackingMonthFigures(it.groups, it).expectedIncomeMinor }
    }

    private fun set(
        category: String,
        amount: Long,
    ) = mutation(BudgetReorderKind.SET_CATEGORY_AMOUNT, category, """{"month":"2026-11","amountMinor":$amount}""")

    private fun delete(
        category: String,
        transferTo: String? = null,
    ) = mutation(BudgetReorderKind.DELETE_CATEGORY, category, null, transferTo)

    private fun deleteGroup(
        group: String,
        transferTo: String?,
    ) = mutation(BudgetReorderKind.DELETE_CATEGORY_GROUP, group, null, transferTo)

    private fun mutation(
        kind: BudgetReorderKind,
        itemId: String,
        payload: String?,
        targetId: String? = null,
    ) = QueuedBudgetReorder(
        budgetId = "budget",
        scopeId = "budget-2026-11",
        kind = kind,
        itemId = itemId,
        targetId = targetId,
        desiredOrder = emptyList(),
        encryptionPassword = null,
        payloadJson = payload,
    )

    private val month =
        record(
            type = "budget-month",
            id = "2026-11",
            json =
                """{"month":"2026-11","toBudget":null,"totalBudgeted":2900,"totalSpent":0,"totalIncome":0,""" +
                    """"categoryGroups":[{"id":"income","is_income":true,"budgeted":6000,"categories":[""" +
                    """{"id":"salary","budgeted":5000},{"id":"bonus","budgeted":1000},{"name":"No id","hidden":true,"budgeted":40}]},""" +
                    """{"id":"home","is_income":false,"categories":[{"id":"rent","budgeted":2500},{"id":"food","budgeted":300},""" +
                    """{"id":"fuel","budgeted":100}]}]}""",
        )

    private val twoIncomeGroups =
        record(
            type = "budget-month",
            id = "2026-11",
            json =
                """{"month":"2026-11","categoryGroups":[{"id":"income","is_income":true,"budgeted":6000,"categories":[""" +
                    """{"id":"salary","budgeted":5000},{"id":"bonus","budgeted":1000}]},""" +
                    """{"id":"gigs","is_income":true,"budgeted":1000,"categories":[{"id":"freelance","budgeted":800},""" +
                    """{"id":"resale","budgeted":200}]}]}""",
        )
}
