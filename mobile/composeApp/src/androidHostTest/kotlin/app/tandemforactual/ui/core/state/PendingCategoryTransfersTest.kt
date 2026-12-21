package app.tandemforactual.ui.core.state

import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.data.database.SearchableBudgetTransaction
import app.tandemforactual.ui.core.format.ENGLISH_TRANSACTION_DATE_LABELS
import app.tandemforactual.ui.core.format.MissingNames
import app.tandemforactual.ui.core.session.BudgetReorderKind
import app.tandemforactual.ui.core.session.QueuedBudgetReorder
import app.tandemforactual.ui.feature.activity.SearchCounting
import app.tandemforactual.ui.feature.activity.buildSearchActivityRecords
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** A queued delete with a transfer category shows the moved budgets and transactions as Actual does once it syncs. */
class PendingCategoryTransfersTest {
    @Test
    fun theTransferCategoryTakesTheDeletedCategorysBudgetSpendingAndBalance() {
        val summary = summary(envelopeDecember, listOf(delete("utilities", "coffee")))!!

        assertEquals(Row(22_000, -22_495, 31_082, true), summary.row("coffee"))
        assertNull(summary.rowOrNull("utilities"))
        assertEquals(Row(5_000, -1_000, 4_000, false), summary.row("internet"))
        assertEquals(listOf(4_000L, 31_082L, 50_000L), summary.groups.map { it.balanceMinor })
        assertEquals(5_000L, summary.toBudgetMinor)
        assertEquals(35_082L, summary.totalBalanceMinor)
        assertEquals(-23_495L, summary.totalSpentMinor)
        assertEquals(mapOf("utilities" to "coffee"), summary.categoryTransfers)
    }

    @Test
    fun aRestoreQueuedBehindTheDeleteMovesNothing() {
        val restore = mutation(BudgetReorderKind.RESTORE_CATEGORY, "utilities", null)
        val summary = summary(envelopeDecember, listOf(delete("utilities", "coffee"), restore), deleted = emptySet())!!

        assertEquals(Row(4_000, -3_082, 918, false), summary.row("coffee"))
        assertEquals(Row(18_000, -19_413, 30_164, false), summary.row("utilities"))
        assertEquals(emptyMap(), summary.categoryTransfers)
    }

    @Test
    fun aDeleteWithoutATransferCategoryMovesNothing() {
        val summary = summary(envelopeDecember, listOf(delete("utilities", null)))!!

        assertEquals(Row(4_000, -3_082, 918, false), summary.row("coffee"))
        assertEquals(emptyMap(), summary.categoryTransfers)
    }

    @Test
    fun aBudgetSetBeforeTheDeleteMovesWithItAndComesOutOfToBudget() {
        val summary = summary(envelopeDecember, listOf(set("utilities", 20_000), delete("utilities", "coffee")))!!

        assertEquals(Row(24_000, -22_495, 33_082, true), summary.row("coffee"))
        assertEquals(3_000L, summary.toBudgetMinor)
        assertEquals(37_082L, summary.totalBalanceMinor)
    }

    @Test
    fun aTrackingBudgetMovesTheSameFiguresAndKeepsItsTotals() {
        val summary = summary(trackingDecember, listOf(delete("utilities", "coffee")))!!

        assertEquals(Row(22_000, -22_495, 3_505, true), summary.row("coffee"))
        assertNull(summary.toBudgetMinor)
        assertEquals(27_000L, summary.totalBudgetedMinor)
    }

    @Test
    fun aTrackingIncomeCategoryMovesItsIncomeButNotItsBudget() {
        val summary = summary(trackingDecember, listOf(delete("bonus", "salary")), deleted = setOf("bonus"))!!

        assertEquals(Row(5_000, 4_300, 700, true), summary.row("salary"))
        assertEquals(4_300L, summary.totalIncomeMinor)
    }

    @Test
    fun aGroupDeleteMovesEveryCategoryInTheGroupAndDropsTheGroup() {
        val summary = summary(envelopeDecember, listOf(deleteGroup("bills", "coffee")), deleted = emptySet())!!

        assertEquals(Row(27_000, -23_495, 35_082, true), summary.row("coffee"))
        assertEquals(listOf("food", "income"), summary.groups.map { it.id })
        assertEquals(5_000L, summary.toBudgetMinor)
    }

    @Test
    fun aCategoryDeletedIntoOneThatIsThenDeletedEndsInTheLastTransferCategory() {
        val deletes = listOf(delete("utilities", "internet"), delete("internet", "coffee"))
        val summary = summary(envelopeDecember, deletes, deleted = setOf("utilities", "internet"))!!

        assertEquals(Row(27_000, -23_495, 35_082, true), summary.row("coffee"))
        assertEquals(mapOf("utilities" to "coffee", "internet" to "coffee"), summary.categoryTransfers)
    }

    @Test
    fun aGroupDeleteAlsoSendsTheTransactionsOfCategoriesDeletedFromItEarlier() {
        val deletes = listOf(delete("utilities", "internet"), deleteGroup("bills", "coffee"))

        assertEquals(
            mapOf("utilities" to "coffee", "internet" to "coffee"),
            pendingCategoryTransfers(deletes, mapOf("utilities" to "bills", "internet" to "bills", "coffee" to "food")),
        )
        assertEquals(emptyMap(), pendingCategoryTransfers(listOf(deleteGroup("bills", null)), mapOf("utilities" to "bills")))
        assertEquals(emptyMap(), pendingCategoryTransfers(listOf(delete("coffee", "coffee")), emptyMap()))
        val withTarget = mutation(BudgetReorderKind.SET_CATEGORY_AMOUNT, "coffee", null, "salary")
        assertEquals(emptyMap(), pendingCategoryTransfers(listOf(withTarget), emptyMap()))
    }

    @Test
    fun envelopeOverspendingThatNoLongerHappensReturnsToToBudget() {
        val summary = summary(envelopeDecember, listOf(delete("utilities", "coffee")), history = listOf(envelopeNovember))!!

        assertEquals(Row(22_000, -22_495, 29_082, true), summary.row("coffee"))
        assertEquals(7_000L, summary.toBudgetMinor)
        assertEquals(0L, summary.lastMonthOverspentMinor)
        assertEquals(50_000L, summary.incomeAvailableMinor)
        assertEquals(33_082L, summary.totalBalanceMinor)
    }

    @Test
    fun overspendingTwoMonthsBackAlsoChangesWhatIsAvailable() {
        val january = month("2027-01", envelopeJanuaryJson)
        val summary = summary(january, listOf(delete("utilities", "coffee")), history = listOf(envelopeNovember, envelopeDecember))!!

        assertEquals(Row(1_000, 0, 30_082, true), summary.row("coffee"))
        assertEquals(12_000L, summary.toBudgetMinor)
        assertEquals(1_000L, summary.incomeAvailableMinor)
        assertEquals(0L, summary.lastMonthOverspentMinor)
    }

    @Test
    fun trackingRolloverFollowsTheTransferCategory() {
        val summary = summary(trackingDecember, listOf(delete("utilities", "coffee")), history = listOf(trackingNovember))!!

        assertEquals(Row(22_000, -22_495, -495, true), summary.row("coffee"))
        assertNull(summary.toBudgetMinor)
        assertEquals(-8_000L, summary.totalBalanceMinor)
    }

    @Test
    fun anEnvelopeTransferCategoryThatRollsOverCarriesTheWholeLeftover() {
        val rolling = month("2026-11", envelopeNovemberJson.replace("""-2000,"carryover":false""", """-2000,"carryover":true"""))
        val december = month("2026-12", envelopeDecemberJson.replace(""""balance":918""", """"balance":-1082"""))
        val summary = summary(december, listOf(delete("utilities", "coffee")), history = listOf(rolling))!!

        assertEquals(Row(22_000, -22_495, 29_082, true), summary.row("coffee"))
        assertEquals(5_000L, summary.toBudgetMinor)
    }

    @Test
    fun aCategoryMissingFromAnEarlierMonthStartsAfresh() {
        val empty = month("2026-11", """{"month":"2026-11","categoryGroups":[]}""")
        val summary = summary(envelopeDecember, listOf(delete("utilities", "coffee")), history = listOf(empty))!!

        assertEquals(Row(22_000, -22_495, 31_082, true), summary.row("coffee"))
        assertEquals(5_000L, summary.toBudgetMinor)
    }

    @Test
    fun pendingActivityInTheDeletedCategoryCountsInTheTransferCategory() {
        val summary = summary(envelopeDecember, listOf(delete("utilities", "coffee")))!!.withPendingActivity(mapOf("utilities" to -500L))

        assertEquals(Row(22_000, -22_995, 30_582, true), summary.row("coffee"))
        assertEquals(-23_995L, summary.totalSpentMinor)
    }

    @Test
    fun transactionsInADeletedCategoryShowInTheTransferCategory() {
        val transaction = record(type = "transaction", id = "bill").copy(categoryId = "utilities", amountMinor = -19_413)
        val categories =
            listOf(
                record(type = "category", id = "coffee", name = "Coffee"),
                record(type = "category", id = "utilities", name = "Utilities"),
            )
        val items =
            buildLiveTransactionItems(
                listOf(transaction),
                emptyList(),
                emptyList(),
                categories,
                null,
                null,
                "2026-12-21",
                ENGLISH_TRANSACTION_DATE_LABELS,
                MissingNames("No payee", "No account"),
                mapOf("utilities" to "coffee"),
            )

        assertEquals("coffee", items.single().categoryId)
        assertEquals("Coffee", items.single().category)
    }

    @Test
    fun searchFindsADeletedCategorysTransactionsInTheTransferCategory() {
        val transaction =
            SearchableBudgetTransaction(
                recordId = "bill",
                recordDate = "2026-12-05",
                accountId = null,
                categoryId = "utilities",
                payeeId = null,
                amountMinor = -19_413,
                notes = null,
                cleared = null,
                reconciled = null,
                approved = null,
                matched = null,
                transfer = false,
            )
        val indexed =
            buildSearchActivityRecords(
                records = listOf(transaction),
                accounts = emptyMap(),
                payees = emptyMap(),
                categories = mapOf("coffee" to "Coffee", "utilities" to "Utilities"),
                categoryGroups = emptyMap(),
                missing = MissingNames("No payee", "No account"),
                counted = SearchCounting(emptySet(), emptyMap()),
                categoryTransfers = mapOf("utilities" to "coffee"),
            )

        assertEquals("coffee", indexed.single().categoryId)
        assertEquals("Coffee", indexed.single().category)
        assertTrue(indexed.single().inCategory("coffee"))
    }

    @Test
    fun categoryGroupsComeFromRecordsWithQueuedMoves() {
        val records =
            listOf(
                record(type = "category", id = "coffee", json = """{"group":"food"}"""),
                record(type = "category", id = "utilities", json = """{"cat_group":"bills"}"""),
                record(type = "category", id = "internet", json = """{"group_id":"bills"}"""),
                record(type = "category", id = "loose", json = """{}"""),
                record(type = "category", id = "moved"),
            )

        assertEquals(
            mapOf("coffee" to "food", "utilities" to "bills", "internet" to "bills", "moved" to "food"),
            categoryGroupIds(records, mapOf("moved" to "food")),
        )
    }

    private data class Row(
        val assigned: Long,
        val activity: Long,
        val balance: Long,
        val pending: Boolean,
    )

    private fun LiveBudgetMonthSummary.rowOrNull(id: String) =
        groups
            .flatMap {
                it.categories
            }.firstOrNull { it.id == id }
            ?.let { Row(it.assignedMinor, it.activityMinor, it.balanceMinor, it.pendingChanges) }

    private fun LiveBudgetMonthSummary.row(id: String) = rowOrNull(id)!!

    private fun summary(
        month: BudgetRecordEntity,
        mutations: List<QueuedBudgetReorder>,
        deleted: Set<String> = setOf("utilities"),
        history: List<BudgetRecordEntity> = emptyList(),
    ) = liveBudgetMonthSummary(
        month,
        emptyList(),
        emptyList(),
        deletedCategoryIds = deleted,
        pendingBudgetMutations = mutations,
        monthHistory = history + month,
    )

    private fun set(
        category: String,
        amount: Long,
    ) = mutation(BudgetReorderKind.SET_CATEGORY_AMOUNT, category, """{"month":"2026-12","amountMinor":$amount}""")

    private fun delete(
        category: String,
        transferTo: String?,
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

    private val envelopeNovemberJson =
        """{"month":"2026-11","toBudget":8000,"categoryGroups":[""" +
            """{"id":"bills","is_income":false,"categories":[""" +
            """{"id":"utilities","budgeted":5000,"spent":-1000,"balance":31577,"carryover":false}]},""" +
            """{"id":"food","is_income":false,"categories":[""" +
            """{"id":"coffee","budgeted":1000,"spent":-3000,"balance":-2000,"carryover":false}]}]}"""

    private val envelopeNovember = month("2026-11", envelopeNovemberJson)

    private val envelopeDecemberJson =
        """{"month":"2026-12","toBudget":5000,"incomeAvailable":50000,"lastMonthOverspent":-2000,"totalBalance":35082,""" +
            """"totalSpent":-23495,"categoryGroups":[""" +
            """{"id":"bills","is_income":false,"categories":[""" +
            """{"id":"utilities","budgeted":18000,"spent":-19413,"balance":30164,"carryover":false},""" +
            """{"id":"internet","budgeted":5000,"spent":-1000,"balance":4000,"carryover":false}]},""" +
            """{"id":"food","is_income":false,"categories":[""" +
            """{"id":"coffee","budgeted":4000,"spent":-3082,"balance":918,"carryover":false}]},""" +
            """{"id":"income","is_income":true,"categories":[{"id":"salary","received":50000}]}]}"""

    private val envelopeDecember = month("2026-12", envelopeDecemberJson)

    private val envelopeJanuaryJson =
        """{"month":"2027-01","toBudget":10000,"incomeAvailable":-1000,"lastMonthOverspent":0,"categoryGroups":[""" +
            """{"id":"bills","is_income":false,"categories":[""" +
            """{"id":"utilities","budgeted":0,"spent":0,"balance":30164,"carryover":false}]},""" +
            """{"id":"food","is_income":false,"categories":[""" +
            """{"id":"coffee","budgeted":1000,"spent":0,"balance":1918,"carryover":false}]}]}"""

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
