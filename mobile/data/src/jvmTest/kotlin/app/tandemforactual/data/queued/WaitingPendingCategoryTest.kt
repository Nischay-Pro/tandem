package app.tandemforactual.data.queued

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject

/** Spending and income in categories still waiting to be created count in the month and the months after it. */
class WaitingPendingCategoryTest {
    private val edits =
        listOf(
            QueuedBudgetEdit(QueuedEditKind.CREATE_CATEGORY, "pets", null, null, "new-pets", groupId = "everyday", name = "Pets"),
            QueuedBudgetEdit(QueuedEditKind.CREATE_CATEGORY, "bonus", null, null, "new-bonus", groupId = "income", name = "Bonus"),
            QueuedBudgetEdit(QueuedEditKind.CREATE_CATEGORY_GROUP, "side", null, null, "new-side", name = "Side", income = true),
            QueuedBudgetEdit(QueuedEditKind.CREATE_CATEGORY, "tips", null, null, "new-tips", groupId = "side", name = "Tips"),
        )
    private val activity = WaitingActivity(mapOf("2026-11" to mapOf("pets" to -500L, "bonus" to 300L, "tips" to 200L)))

    @Test
    fun anEnvelopeMonthCountsSpendingAndIncomeInNewCategories() {
        val (november, december) =
            queuedMonths(
                listOf("2026-11" to month("2026-11", true), "2026-12" to month("2026-12", true)),
                edits,
                activity,
            )

        assertEquals(
            listOf(1_500L, 1_500L, -500L, -500L, 1_500L, 0L),
            november.second.numbers("toBudget", "incomeAvailable", "totalSpent", "totalBalance", "totalIncome", "lastMonthOverspent"),
        )
        assertEquals(listOf(1_000L, 1_500L, -500L), december.second.numbers("toBudget", "incomeAvailable", "lastMonthOverspent"))
    }

    @Test
    fun aTrackingMonthCountsSpendingInANewCategory() {
        val (november, _) =
            queuedMonths(
                listOf("2026-11" to month("2026-11", false), "2026-12" to month("2026-12", false)),
                edits,
                activity,
            )

        assertEquals(listOf(-500L, -500L), november.second.numbers("totalSpent", "totalBalance"))
    }

    @Test
    fun aTrackingMonthKeepsIncomeDeletedIntoANewShownIncomeCategory() {
        val deleteIntoBonus =
            edits + QueuedBudgetEdit(QueuedEditKind.DELETE_CATEGORY, "salary", "bonus", null, "delete-salary")
        val (november, _) =
            queuedMonths(
                listOf("2026-11" to month("2026-11", false), "2026-12" to month("2026-12", false)),
                deleteIntoBonus,
                WaitingActivity(),
            )

        assertEquals(listOf(1_000L), november.second.numbers("totalIncome"))
    }

    @Test
    fun spendingInANewCategoryDeletedWhileWaitingCountsInItsTransferCategory() {
        val deleted = edits.take(1) + QueuedBudgetEdit(QueuedEditKind.DELETE_CATEGORY, "pets", "food", null, "delete-pets")
        val (november, _) =
            queuedMonths(
                listOf("2026-11" to month("2026-11", true), "2026-12" to month("2026-12", true)),
                deleted,
                WaitingActivity(mapOf("2026-11" to mapOf("pets" to -500L, "food" to -100L))),
            )

        assertEquals(-600L, november.second.category("food").long("spent"))
        assertEquals(-600L, november.second.category("food").long("balance"))
        assertEquals(-600L, november.second.long("totalSpent"))
    }

    @Test
    fun aChainOfDeletesOfNewCategoriesEndsInTheLastTransferCategory() {
        val chain =
            edits.take(1) +
                QueuedBudgetEdit(QueuedEditKind.CREATE_CATEGORY, "toys", null, null, "new-toys", groupId = "everyday", name = "Toys") +
                QueuedBudgetEdit(QueuedEditKind.DELETE_CATEGORY, "pets", "toys", null, "delete-pets") +
                QueuedBudgetEdit(QueuedEditKind.DELETE_CATEGORY, "toys", "food", null, "delete-toys")
        val (november, _) =
            queuedMonths(
                listOf("2026-11" to month("2026-11", true), "2026-12" to month("2026-12", true)),
                chain,
                WaitingActivity(mapOf("2026-11" to mapOf("pets" to -500L, "toys" to -50L))),
            )

        assertEquals(-550L, november.second.category("food").long("spent"))
    }

    @Test
    fun spendingInANewCategoryDeletedWithoutATransferCategoryCountsNowhere() {
        val deleted = edits.take(1) + QueuedBudgetEdit(QueuedEditKind.DELETE_CATEGORY, "pets", null, null, "delete-pets")
        val (november, _) =
            queuedMonths(
                listOf("2026-11" to month("2026-11", true), "2026-12" to month("2026-12", true)),
                deleted,
                WaitingActivity(mapOf("2026-11" to mapOf("pets" to -500L))),
            )

        assertEquals(0L, november.second.category("food").long("spent"))
        assertEquals(0L, november.second.long("totalSpent"))
    }

    private fun JsonObject.category(id: String) =
        objects("categoryGroups").flatMap { it.objects("categories") }.first { it.text("id") == id }

    private fun JsonObject.numbers(vararg keys: String): List<Long?> = keys.map { long(it) }

    private fun month(
        id: String,
        envelope: Boolean,
    ): JsonObject {
        val summary =
            if (envelope) {
                """"toBudget":1000,"incomeAvailable":1000,"lastMonthOverspent":0,"forNextMonth":0,"""
            } else {
                ""
            }
        return Json
            .parseToJsonElement(
                """{"month":"$id",$summary"totalBudgeted":0,"totalSpent":0,"totalBalance":0,"totalIncome":1000,""" +
                    """"categoryGroups":[{"id":"everyday","is_income":false,"categories":[""" +
                    """{"id":"food","budgeted":0,"spent":0,"balance":0,"carryover":false}]},""" +
                    """{"id":"income","is_income":true,"categories":[{"id":"salary","received":1000}]}]}""",
            ).jsonObject
    }
}
