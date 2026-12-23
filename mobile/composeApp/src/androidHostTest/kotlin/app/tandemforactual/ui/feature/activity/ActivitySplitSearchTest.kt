package app.tandemforactual.ui.feature.activity

import app.tandemforactual.data.database.SearchableBudgetTransaction
import app.tandemforactual.ui.core.format.MissingNames
import app.tandemforactual.ui.core.format.asUiText
import app.tandemforactual.ui.core.search.ActivitySearchField
import app.tandemforactual.ui.core.search.ActivitySearchFilter
import app.tandemforactual.ui.core.search.findActivitySearchMatches
import app.tandemforactual.ui.core.search.prepareActivitySearch
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ActivitySplitSearchTest {
    private val records =
        buildSearchActivityRecords(
            records =
                listOf(
                    transaction(
                        "split",
                        -1_100,
                        "holiday shop",
                        splitJson = """{"id":"split","subtransactions":[{"id":"part-1","amount":-600},{"id":"part-2","amount":-500}]}""",
                    ),
                    transaction("part-1", -600, "milk", category = "food"),
                    transaction("part-2", -500, null, category = "home"),
                    transaction("plain", -250, "holiday snack", category = "food"),
                ),
            accounts = mapOf("checking" to "Checking"),
            payees = mapOf("market" to "Corner Market"),
            categories = mapOf("food" to "Food", "home" to "Home"),
            categoryGroups = emptyMap(),
            missing = MissingNames("No payee", "No account"),
            counted = SearchCounting(emptySet(), emptyMap()),
        )

    @Test
    fun aSplitsOwnNoteAndTotalFindIt() {
        assertEquals(listOf("split", "plain"), find("holiday"))
        assertEquals(listOf("split"), find("11.00"))
        assertEquals(listOf("split"), find("", ActivitySearchField.OUTFLOW_AT_LEAST to "1000"))

        val row = records.first().toTransactionItem(null, null, todayIso = "2026-11-14")
        assertEquals("Split", row.category)
        assertTrue(row.isSplitParent)
        assertEquals(-1_100, row.amountMinorUnits)
    }

    @Test
    fun aSplitWhosePartsAreFoundIsNotListedOnTopOfThem() {
        assertEquals(listOf("part-1"), find("milk"))
        assertEquals(listOf("part-1", "part-2", "plain"), find("corner"))
        assertEquals(listOf("part-1", "part-2", "plain"), find("", ActivitySearchField.ACCOUNT to "checking"))
        assertEquals(listOf("part-1", "part-2", "plain"), findActivitySearchMatches(records, null).map { records[it].recordId })
    }

    @Test
    fun everyFilterThePartsMatchListsThemWithoutTheirSplit() {
        val both = listOf("part-1", "part-2")
        listOf(
            ActivitySearchField.ACCOUNT_IN to "checking",
            ActivitySearchField.ACCOUNT_NOT_IN to "savings",
            ActivitySearchField.PAYEE_CONTAINS to "market",
            ActivitySearchField.PAYEE_IN to "market",
            ActivitySearchField.DATE_MONTH to "2026-11",
            ActivitySearchField.DATE_ON to "2026-11-14",
            ActivitySearchField.DATE_RANGE to "2026-11-01..2026-11-30",
            ActivitySearchField.OUTFLOW_AT_LEAST to "0",
            ActivitySearchField.OUTFLOW_AT_LEAST to "200",
            ActivitySearchField.CLEARED to "",
            ActivitySearchField.UNRECONCILED to "",
            ActivitySearchField.NO_RECEIPT to "",
        ).forEach { filter ->
            val found = find("", filter)
            assertEquals(both + "plain", found, filter.toString())
            assertEquals(-1_350L, records.filter { it.recordId in found }.sumOf { it.amountMinorUnits }, filter.toString())
        }
        assertEquals(listOf("part-1", "plain"), find("", ActivitySearchField.CATEGORY_IN to "food"))
        assertEquals(listOf("part-2"), find("", ActivitySearchField.CATEGORY to "home"))
        assertEquals(listOf("part-1"), find("", ActivitySearchField.OUTFLOW_AT_LEAST to "600"))
        assertEquals(emptyList(), find("", ActivitySearchField.CATEGORY to "Uncategorized"))
        assertEquals(emptyList(), find("", ActivitySearchField.SPENDING to ""))
    }

    @Test
    fun aSplitsOwnPayeeFindsItOnlyWhereNoFigureIsBehindTheFilter() {
        val paid = records.map { if (it.splitPartIds == null) it.copy(payeeId = "other", payee = "Other shop") else it }

        fun found(field: ActivitySearchField) =
            findActivitySearchMatches(paid, prepareActivitySearch("", listOf(ActivitySearchFilter(field, "market", "".asUiText()))))
                .map { paid[it].recordId }
        assertEquals(listOf("split"), found(ActivitySearchField.PAYEE_CONTAINS))
        assertEquals(emptyList(), found(ActivitySearchField.PAYEE_IN))
    }

    @Test
    fun aSplitHasNoCategoryToFindItBy() {
        assertEquals(emptyList(), find("split"))
        assertEquals(emptyList(), find("uncategorized"))
    }

    @Test
    fun reportFiltersCountPartsOnly() {
        assertEquals(listOf("part-2"), find("", ActivitySearchField.CATEGORY_NOT_IN to "food"))
        assertEquals(emptyList(), find("11.00", ActivitySearchField.CATEGORY_NOT_IN to "food"))
        assertEquals(emptyList(), find("11.00", ActivitySearchField.PAYEE_IN to "market"))
    }

    @Test
    fun aPartPaidToATransferPayeeIsATransferWhateverItsFlagSays() {
        val part = transaction("part-3", -500, null).copy(payeeId = "to-savings")

        fun item(transferPayees: Set<String>) =
            buildSearchActivityRecords(
                records = listOf(part),
                accounts = mapOf("checking" to "Checking"),
                payees = mapOf("to-savings" to "High-yield savings"),
                categories = emptyMap(),
                categoryGroups = emptyMap(),
                missing = MissingNames("No payee", "No account"),
                counted = SearchCounting(emptySet(), emptyMap()),
                transferPayees = transferPayees,
            ).single().toTransactionItem(null, null, todayIso = "2026-11-14")

        val transfer = item(setOf("to-savings"))
        assertTrue(transfer.isTransfer)
        assertTrue(!transfer.takesCategory)
        assertEquals("High-yield savings", transfer.payee)
        assertTrue(!item(emptySet()).isTransfer)
    }

    private fun find(
        query: String,
        vararg filters: Pair<ActivitySearchField, String>,
    ): List<String?> {
        val prepared = prepareActivitySearch(query, filters.map { (field, value) -> ActivitySearchFilter(field, value, value.asUiText()) })
        return findActivitySearchMatches(records, prepared).map { records[it].recordId }
    }

    private fun transaction(
        id: String,
        amount: Long,
        notes: String?,
        category: String? = null,
        splitJson: String? = null,
    ) = SearchableBudgetTransaction(
        recordId = id,
        recordDate = "2026-11-14",
        accountId = "checking",
        categoryId = category,
        payeeId = "market",
        amountMinor = amount,
        notes = notes,
        cleared = true,
        reconciled = false,
        approved = null,
        matched = null,
        transfer = false,
        isParent = splitJson != null,
        splitJson = splitJson,
    )
}
