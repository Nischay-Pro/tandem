package app.tandemforactual.data.counting

import app.tandemforactual.data.database.SearchableBudgetTransaction
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** Queued category deletes read as Actual reads the budget once they sync, worked by hand from a budget's figures. */
class PendingCategoryDeletesTest {
    @Test
    fun aDeletedCategorysSpendingCountsInItsTransferCategory() {
        val flows = Counting.flows(giftsToTravel.book(december), DECEMBER, USD, CountingOptions())

        assertEquals(mapOf("travel" to 79_138L, "food" to 2_500L), flows.spendingByCategory)
        assertEquals(81_638L, flows.spendingMinor)
        assertEquals(setOf("travel", "food"), giftsToTravel.book(december).categories.keys)
    }

    @Test
    fun aCategoryDeletedWithoutATransferTakesItsRowsNowhereAsAnyDeletedCategory() {
        val deletes = PendingCategoryDeletes(categoryIds = setOf("gifts"))
        val flows = Counting.flows(deletes.book(december), DECEMBER, USD, CountingOptions())

        assertEquals(mapOf("travel" to 18_400L, "food" to 2_500L), flows.spendingByCategory)
        assertEquals(20_900L, flows.spendingMinor)
        assertEquals(listOf("gifts", "travel"), deletes.rows(rows).map { it.categoryId })
    }

    @Test
    fun aDeletedGroupLeavesTheBooksGroups() {
        val deletes = PendingCategoryDeletes(categoryIds = setOf("food"), groupIds = setOf("everyday"))

        assertEquals(listOf("fun"), deletes.book(december).groupIds)
    }

    @Test
    fun nothingQueuedLeavesEveryReadAlone() {
        val none = PendingCategoryDeletes()
        val month = countingJson(MONTH)

        assertSame(december, none.book(december))
        assertSame(rows, none.rows(rows))
        assertSame(month, none.month(month))
        val bodies = listOf(countingJson("""{"id":"gifts","category":"gifts"}"""))
        assertSame(bodies, none.transactionBodies(bodies))
        assertSame(bodies, none.categoryBodies(bodies))
        assertSame(bodies, none.groupBodies(bodies))
    }

    @Test
    fun rowsAndStoredBodiesMoveToTheTransferCategory() {
        assertEquals(listOf("travel", "travel", null), giftsToTravel.rows(rows + row("cash", null)).map { it.categoryId })
        val transactions =
            giftsToTravel.transactionBodies(
                listOf(
                    countingJson("""{"id":"a","category":"gifts"}"""),
                    countingJson("""{"id":"b","category":"food"}"""),
                    countingJson("""{"id":"c"}"""),
                ),
            )
        assertEquals(listOf("travel", "food", null), transactions.map { (it["category"] as? JsonPrimitive)?.content })
        val categories = listOf(countingJson("""{"id":"gifts"}"""), countingJson("""{"id":"travel"}"""))
        assertEquals(listOf(countingJson("""{"id":"travel"}""")), giftsToTravel.categoryBodies(categories))
        val groups = listOf(countingJson("""{"id":"fun"}"""), countingJson("""{"id":"everyday"}"""))
        assertEquals(groups.drop(1), PendingCategoryDeletes(categoryIds = setOf("gifts"), groupIds = setOf("fun")).groupBodies(groups))
    }

    @Test
    fun theMovedBudgetIsAddedToTheTransferCategoryAndTheDeletedRowsGo() {
        val month = giftsToTravel.month(countingJson(MONTH))

        assertEquals(mapOf("fun" to listOf("travel" to 234_400L), "everyday" to listOf("food" to 30_000L)), month.budgets())
        assertEquals("2026-12", (month["month"] as JsonPrimitive).content)
    }

    @Test
    fun aGroupDeleteDropsTheGroupAndMovesEachOfItsBudgets() {
        val deletes =
            PendingCategoryDeletes(
                transfers = mapOf("food" to "travel"),
                categoryIds = setOf("food"),
                groupIds = setOf("everyday"),
                budgetMoves = listOf(CategoryBudgetMove(setOf("food"), "travel")),
            )

        assertEquals(mapOf("fun" to listOf("gifts" to 5_000L, "travel" to 259_400L)), deletes.month(countingJson(MONTH)).budgets())
    }

    @Test
    fun chainedDeletesMoveEveryBudgetOnToTheLastTransfer() {
        val budgets = mapOf("gifts" to 5_000L, "travel" to 229_400L, "food" to 30_000L)
        val chained = listOf(CategoryBudgetMove(setOf("gifts"), "travel"), CategoryBudgetMove(setOf("travel"), "food"))

        assertEquals(mapOf("food" to 264_400L), PendingCategoryDeletes(budgetMoves = chained).budgets(budgets))
        val fresh = listOf(CategoryBudgetMove(setOf("missing"), "new"))
        assertEquals(budgets + ("new" to 0L), PendingCategoryDeletes(budgetMoves = fresh).budgets(budgets))
    }

    @Test
    fun aTrackingMonthKeepsItsAssignedKeyAndRowsWithoutAnIdStay() {
        val month =
            countingJson(
                """{"categoryGroups":[{"id":"fun","categories":[{"id":"gifts","assigned":5000},""" +
                    """{"id":"travel","assigned":1000},{"name":"no id"},{"id":"spare"}]},{"id":"bare"}]}""",
            )
        val moves = listOf(CategoryBudgetMove(setOf("gifts"), "travel"), CategoryBudgetMove(emptySet(), "spare"))
        val moved = PendingCategoryDeletes(categoryIds = setOf("gifts"), budgetMoves = moves).month(month)
        val categories = moved.groupList().first()["categories"] as JsonArray

        assertEquals(
            listOf("""{"id":"travel","assigned":6000}""", """{"name":"no id"}""", """{"id":"spare","budgeted":0}"""),
            categories.map { it.toString() },
        )
        assertEquals("""{"id":"bare","categories":[]}""", moved.groupList()[1].toString())
    }

    @Test
    fun spendingIncomeAndBalancesMergeIntoTheTransferCategoryAndTheTotalsLoseOnlyWhatGoesNowhere() {
        val deletes =
            PendingCategoryDeletes(
                transfers = mapOf("gifts" to "travel", "bonus" to "salary"),
                categoryIds = setOf("gifts", "spare", "bonus"),
                budgetMoves = listOf(CategoryBudgetMove(setOf("gifts"), "travel")),
            )
        val month = deletes.month(countingJson(MERGED_MONTH))

        assertEquals(
            listOf(
                """{"id":"travel","budgeted":234400,"spent":-79138,"balance":155262}""",
                """{"id":"salary","received":350000}""",
            ),
            month.groupList().flatMap { it["categories"] as JsonArray }.map { it.toString() },
        )
        assertEquals(listOf(234_400L, -79_138L, 155_262L), listOf("totalBudgeted", "totalSpent", "totalBalance").map { month.long(it) })
        assertEquals(deletes.merged(mapOf("gifts" to 1L)), mapOf("travel" to 1L))
    }

    private fun JsonObject.long(key: String): Long = (this[key] as JsonPrimitive).content.toLong()

    private fun JsonObject.groupList(): List<JsonObject> = (this["categoryGroups"] as JsonArray).map { it as JsonObject }

    private fun JsonObject.budgets(): Map<String, List<Pair<String, Long>>> =
        groupList().associate { group ->
            (group["id"] as JsonPrimitive).content to
                (group["categories"] as JsonArray).map {
                    val category = it as JsonObject
                    (category["id"] as JsonPrimitive).content to (category["budgeted"] as JsonPrimitive).content.toLong()
                }
        }

    private fun row(
        id: String,
        category: String?,
    ) = SearchableBudgetTransaction(id, "2026-12-05", "checking", category, null, -100, null, null, null, null, null, null)

    private val giftsToTravel =
        PendingCategoryDeletes(
            transfers = mapOf("gifts" to "travel"),
            categoryIds = setOf("gifts"),
            budgetMoves = listOf(CategoryBudgetMove(setOf("gifts"), "travel")),
        )

    private val rows = listOf(row("present", "gifts"), row("flight", "travel"))

    private val december =
        CountingBook(
            DEFAULT_ACCOUNTS.associateBy { it.id },
            listOf(category("gifts"), category("travel"), category("food")).associateBy { it.id },
            listOf(tx("present", -60_738, "gifts"), tx("flight", -18_400, "travel"), tx("lunch", -2_500, "food")),
            listOf("fun", "everyday"),
        )

    private companion object {
        const val MERGED_MONTH =
            """{"totalBudgeted":235400,"totalSpent":-79138,"totalBalance":156262,"categoryGroups":[{"id":"fun","categories":[""" +
                """{"id":"gifts","budgeted":5000,"spent":-60738,"balance":-55738},""" +
                """{"id":"travel","budgeted":229400,"spent":-18400,"balance":211000},""" +
                """{"id":"spare","budgeted":1000,"spent":0,"balance":1000}]},""" +
                """{"id":"income","is_income":1,"categories":[{"id":"salary","received":300000},{"id":"bonus","received":50000}]}]}"""

        const val MONTH =
            """{"month":"2026-12","categoryGroups":[{"id":"fun","categories":[{"id":"gifts","budgeted":5000},""" +
                """{"id":"travel","budgeted":229400}]},{"id":"everyday","categories":[{"id":"food","budgeted":30000}]}]}"""
    }
}
