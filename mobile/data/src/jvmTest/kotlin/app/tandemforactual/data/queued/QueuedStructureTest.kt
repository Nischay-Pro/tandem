package app.tandemforactual.data.queued

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.serialization.json.JsonObject

/** A tracking month with new and moved categories waiting to sync, each total worked by hand from Actual's tracking sheet. */
class QueuedStructureTest {
    @Test
    fun aMoveBetweenAHiddenAndAShownGroupJoinsOrLeavesTheTotals() {
        val shown = month(move("gym", "food"))
        val hidden = month(move("water", "old"))

        assertEquals(listOf(31_500L, -12_500L, 19_000L), shown.totals())
        assertEquals(listOf("coffee", "gym"), shown.categoriesOf("food"))
        assertEquals(emptyList(), shown.categoriesOf("old"))
        assertEquals(listOf(26_000L, -11_000L, 15_000L), hidden.totals())
        assertEquals(listOf("gym", "water"), hidden.categoriesOf("old"))
    }

    @Test
    fun aGroupDeleteLeavesTheCategoriesMovedOutOfItFirst() {
        val month = month(move("water", "food"), edit(QueuedEditKind.DELETE_CATEGORY_GROUP, "bills"))

        assertEquals(listOf(10_000L, -3_000L, 7_000L), month.totals())
        assertEquals(listOf("coffee", "water"), month.categoriesOf("food"))
        assertEquals(emptyList(), month.categoriesOf("bills"))
    }

    @Test
    fun aMoveIntoAGroupStillBeingCreatedShowsThatGroup() {
        val month = month(newGroup("home", "Home"), move("water", "home"))

        assertEquals(listOf(30_000L, -12_000L, 18_000L), month.totals())
        assertEquals(listOf("water"), month.categoriesOf("home"))
        assertEquals("Home", month.objects("categoryGroups").last().text("name"))
        assertEquals(listOf("rent", "water"), month(move("water", "unknown")).categoriesOf("bills"))
        assertNull(month(newGroup("home", "Home")).objects("categoryGroups").firstOrNull { it.text("id") == "home" })
    }

    @Test
    fun aBudgetForACategoryStillBeingCreatedCountsWhereItsGroupIsShown() {
        val budget = set("snacks", 2_500)

        assertEquals(listOf(32_500L, -12_000L, 20_500L), month(create("snacks", "food"), budget).totals())
        assertEquals(listOf(32_500L, -12_000L, 20_500L), month(newGroup("home", "Home"), create("snacks", "home"), budget).totals())
        assertEquals(listOf(32_500L, -12_000L, 20_500L), month(create("snacks", "old"), move("snacks", "food"), budget).totals())
        val uncounted = listOf(create("snacks", "old"), create("snacks", "income"), create("snacks", null))
        uncounted.forEach { assertEquals(listOf(30_000L, -12_000L, 18_000L), month(it, budget).totals()) }
        assertEquals(
            listOf(30_000L, -12_000L, 18_000L),
            month(newGroup("side", "Side income", income = true), create("snacks", "side"), budget).totals(),
        )
        val deleted = edit(QueuedEditKind.DELETE_CATEGORY, "snacks")
        assertEquals(listOf(30_000L, -12_000L, 18_000L), month(create("snacks", "food"), budget, deleted).totals())
    }

    @Test
    fun aCategoryDeletedIntoOneStillBeingCreatedKeepsItsSpendingInTheTotals() {
        val delete = edit(QueuedEditKind.DELETE_CATEGORY, "coffee", target = "snacks")
        val moved = month(create("snacks", "food"), delete)
        val raised = month(create("snacks", "food"), delete, set("snacks", 7_000))

        assertEquals(listOf(30_000L, -12_000L, 18_000L), moved.totals())
        assertEquals(emptyList(), moved.categoriesOf("food"))
        assertEquals(38_000L, trackingSaved(moved))
        assertEquals(listOf(31_000L, -12_000L, 19_000L), raised.totals())
    }

    @Test
    fun aWaitingHideTakesAGroupOrCategoryOutOfTheTotalsAndAShowBringsItBack() {
        val hideFood = edit(QueuedEditKind.HIDE_CATEGORY_GROUP, "food")
        val hideCoffee = edit(QueuedEditKind.HIDE_CATEGORY, "coffee")

        assertEquals(listOf(24_000L, -10_000L, 14_000L), month(hideFood).totals())
        assertEquals(listOf(24_000L, -10_000L, 14_000L), month(hideCoffee).totals())
        assertEquals(listOf(31_500L, -12_500L, 19_000L), month(edit(QueuedEditKind.SHOW_CATEGORY_GROUP, "old")).totals())
        assertEquals(listOf(31_500L, -12_500L, 19_000L), month(edit(QueuedEditKind.SHOW_CATEGORY, "gym"), move("gym", "food")).totals())
        assertEquals(listOf(30_000L, -12_000L, 18_000L), month(hideCoffee, edit(QueuedEditKind.SHOW_CATEGORY, "coffee")).totals())
        assertEquals(listOf(30_000L, -12_000L, 18_000L), month(edit(QueuedEditKind.HIDE_CATEGORY_GROUP, "old")).totals())
    }

    private fun trackingSaved(month: JsonObject) = month.long("totalIncome")!! + month.long("totalSpent")!!

    private fun month(vararg edits: QueuedBudgetEdit) = december.withQueuedEdits("2026-12", edits.toList(), emptyList())

    private fun JsonObject.totals() = listOf(long("totalBudgeted"), long("totalSpent"), long("totalBalance"))

    private fun JsonObject.categoriesOf(group: String) =
        objects("categoryGroups").first { it.text("id") == group }.objects("categories").map { it.text("id") }

    private fun set(
        category: String,
        amount: Long,
    ) = edit(QueuedEditKind.SET_CATEGORY_AMOUNT, category, """{"month":"2026-12","amountMinor":$amount}""")

    private fun move(
        category: String,
        group: String,
    ) = structure(QueuedEditKind.MOVE_CATEGORY_TO_GROUP, category, group)

    private fun create(
        category: String,
        group: String?,
    ) = structure(QueuedEditKind.CREATE_CATEGORY, category, group)

    private fun newGroup(
        id: String,
        name: String,
        income: Boolean = false,
    ) = QueuedBudgetEdit(QueuedEditKind.CREATE_CATEGORY_GROUP, id, null, null, "group:$id", name = name, income = income)

    private fun structure(
        kind: QueuedEditKind,
        category: String,
        group: String?,
    ) = QueuedBudgetEdit(kind, category, null, null, "$kind:$category", groupId = group)

    private val december =
        payload(
            """{"month":"2026-12","toBudget":null,"totalBudgeted":30000,"totalSpent":-12000,"totalBalance":18000,"totalIncome":50000,""" +
                """"categoryGroups":[""" +
                """{"id":"income","is_income":true,"categories":[""" +
                """{"id":"salary","budgeted":60000,"received":50000,"balance":10000}]},""" +
                """{"id":"bills","is_income":false,"categories":[""" +
                """{"id":"rent","budgeted":20000,"spent":-9000,"balance":11000},""" +
                """{"id":"water","budgeted":4000,"spent":-1000,"balance":3000}]},""" +
                """{"id":"food","is_income":false,"categories":[{"id":"coffee","budgeted":6000,"spent":-2000,"balance":4000}]},""" +
                """{"id":"old","is_income":false,"hidden":true,"categories":[""" +
                """{"id":"gym","budgeted":1500,"spent":-500,"balance":1000}]}]}""",
        )
}
