package app.tandemforactual.data.queued

import app.tandemforactual.data.counting.Counting
import app.tandemforactual.data.counting.CountingBook
import app.tandemforactual.data.counting.CountingOptions
import app.tandemforactual.data.counting.DECEMBER
import app.tandemforactual.data.counting.DEFAULT_ACCOUNTS
import app.tandemforactual.data.counting.USD
import app.tandemforactual.data.counting.category
import app.tandemforactual.data.counting.countingJson
import app.tandemforactual.data.counting.tx
import app.tandemforactual.data.database.SearchableBudgetTransaction
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** Budget edits waiting to sync read as Actual reads the budget once they do, worked by hand from a budget's figures. */
class WaitingEditsTest {
    @Test
    fun aDeletedCategorysSpendingCountsInItsTransferCategory() {
        val flows = Counting.flows(giftsToTravel.book(december), DECEMBER, USD, CountingOptions())

        assertEquals(mapOf("travel" to 79_138L, "food" to 2_500L), flows.spendingByCategory)
        assertEquals(setOf("travel", "food"), giftsToTravel.book(december).categories.keys)
        assertEquals(mapOf("gifts" to "travel"), giftsToTravel.transfers)
    }

    @Test
    fun aCategoryDeletedWithoutATransferTakesItsRowsNowhere() {
        val waiting = WaitingEdits(listOf(edit(QueuedEditKind.DELETE_CATEGORY, "gifts")))
        val flows = Counting.flows(waiting.book(december), DECEMBER, USD, CountingOptions())

        assertEquals(mapOf("travel" to 18_400L, "food" to 2_500L), flows.spendingByCategory)
        assertSame(rows, waiting.rows(rows))
    }

    @Test
    fun aDeletedGroupLeavesTheBooksGroupsWithItsCategories() {
        val waiting = WaitingEdits(listOf(edit(QueuedEditKind.DELETE_CATEGORY_GROUP, "everyday")), mapOf("food" to "everyday"))
        val empty = WaitingEdits(listOf(edit(QueuedEditKind.DELETE_CATEGORY_GROUP, "fun")))

        assertEquals(listOf("fun"), waiting.book(december).groupIds)
        assertEquals(setOf("gifts", "travel"), waiting.book(december).categories.keys)
        assertEquals(emptySet<String>(), empty.categoryIds)
        assertEquals(listOf("everyday"), empty.book(december).groupIds)
    }

    @Test
    fun nothingWaitingLeavesEveryReadAlone() {
        val none = WaitingEdits(listOf(edit(QueuedEditKind.SET_CATEGORY_AMOUNT, "gifts", """{"month":"2026-12","amountMinor":1}""")))
        val bodies = listOf(countingJson("""{"id":"gifts","category":"gifts"}"""))
        val months = listOf("2026-12" to countingJson("{}"), "2026-11" to countingJson("{}"))

        assertSame(december, none.book(december))
        assertSame(rows, none.rows(rows))
        assertSame(bodies, none.transactionBodies(bodies))
        assertSame(bodies, none.categoryBodies(bodies))
        assertSame(bodies, none.groupBodies(bodies))
        assertEquals(months.reversed(), WaitingEdits().months(months))
        assertEquals(emptyList<Pair<String, JsonObject>>(), none.months(emptyList()))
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
        assertEquals(categories.drop(1), giftsToTravel.categoryBodies(categories))
        val groups = listOf(countingJson("""{"id":"fun"}"""), countingJson("""{"id":"everyday"}"""))
        val groupDelete = WaitingEdits(listOf(edit(QueuedEditKind.DELETE_CATEGORY_GROUP, "fun")), mapOf("gifts" to "fun"))
        assertEquals(groups.drop(1), groupDelete.groupBodies(groups))
    }

    @Test
    fun monthsReadAsTheBudgetScreensMonthReadsThem() {
        val month = countingJson(MONTH)
        val expected = month.withQueuedEdits("2026-12", giftsToTravel.edits, emptyList())

        assertEquals(listOf("2026-12" to expected), giftsToTravel.months(listOf("2026-12" to month)))
    }

    @Test
    fun countingKeysOnlyOnTheDeletesStillStanding() {
        val amount = edit(QueuedEditKind.SET_CATEGORY_AMOUNT, "food", """{"month":"2026-12","amountMinor":1}""")
        val delete = edit(QueuedEditKind.DELETE_CATEGORY, "gifts", target = "travel")
        val restore = edit(QueuedEditKind.RESTORE_CATEGORY, "gifts")
        val group = edit(QueuedEditKind.DELETE_CATEGORY_GROUP, "fun")
        val groupOf = mapOf("gifts" to "fun")

        assertEquals(WaitingEdits(listOf(delete)), WaitingEdits(listOf(amount, delete), groupOf).deletes())
        assertEquals(WaitingEdits(), WaitingEdits(listOf(delete, restore, amount), groupOf).deletes())
        assertEquals(WaitingEdits(listOf(group), groupOf), WaitingEdits(listOf(amount, group), groupOf).deletes())
    }

    @Test
    fun newAndMovedCategoriesTakeTheirWaitingGroup() {
        val edits =
            listOf(
                QueuedBudgetEdit(QueuedEditKind.CREATE_CATEGORY, "snacks", null, null, "create", groupId = "everyday"),
                QueuedBudgetEdit(QueuedEditKind.REFRESH_CATEGORY_CREATE, "tea", null, null, "refresh", groupId = "everyday"),
                QueuedBudgetEdit(QueuedEditKind.MOVE_CATEGORY_TO_GROUP, "gifts", null, null, "move", groupId = "everyday"),
                QueuedBudgetEdit(QueuedEditKind.MOVE_CATEGORY_TO_GROUP, "travel", null, null, "lost"),
                QueuedBudgetEdit(QueuedEditKind.CREATE_CATEGORY_GROUP, "home", null, null, "group", groupId = "x"),
            )

        assertEquals(
            mapOf("gifts" to "everyday", "travel" to "fun", "snacks" to "everyday", "tea" to "everyday"),
            waitingGroupOf(mapOf("gifts" to "fun", "travel" to "fun"), edits),
        )
    }

    private fun row(
        id: String,
        category: String?,
    ) = SearchableBudgetTransaction(id, "2026-12-05", "checking", category, null, -100, null, null, null, null, null, null)

    private val giftsToTravel = WaitingEdits(listOf(edit(QueuedEditKind.DELETE_CATEGORY, "gifts", target = "travel")))

    private val rows = listOf(row("present", "gifts"), row("flight", "travel"))

    private val december =
        CountingBook(
            DEFAULT_ACCOUNTS.associateBy { it.id },
            listOf(category("gifts"), category("travel"), category("food")).associateBy { it.id },
            listOf(tx("present", -60_738, "gifts"), tx("flight", -18_400, "travel"), tx("lunch", -2_500, "food")),
            listOf("fun", "everyday"),
        )

    private companion object {
        const val MONTH =
            """{"month":"2026-12","toBudget":0,"categoryGroups":[{"id":"fun","categories":[""" +
                """{"id":"gifts","budgeted":5000,"spent":-60738,"balance":-55738},""" +
                """{"id":"travel","budgeted":229400,"spent":-18400,"balance":211000}]}]}"""
    }
}
