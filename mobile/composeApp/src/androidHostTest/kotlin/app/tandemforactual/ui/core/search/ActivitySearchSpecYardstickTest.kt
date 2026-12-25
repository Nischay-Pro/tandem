package app.tandemforactual.ui.core.search

import app.tandemforactual.data.counting.CountingOptions
import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.data.store.ActivityScanOrder
import app.tandemforactual.data.store.ActivitySearchSpec
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.RemoteBudgetRecord
import app.tandemforactual.data.store.findRecords
import app.tandemforactual.data.store.readSearchFacts
import app.tandemforactual.data.store.searchActivityRows
import app.tandemforactual.ui.core.format.MissingNames
import app.tandemforactual.ui.core.format.asUiText
import app.tandemforactual.ui.core.session.newDatabase
import app.tandemforactual.ui.core.session.seedOwnedBudget
import app.tandemforactual.ui.core.state.CountingRecordSet
import app.tandemforactual.ui.feature.activity.ActivityCategoryGroup
import app.tandemforactual.ui.feature.activity.activitySearchSuggestions
import app.tandemforactual.ui.feature.activity.buildSearchActivityRecords
import app.tandemforactual.ui.feature.activity.components.activityQuickFilters
import app.tandemforactual.ui.feature.activity.searchCounting
import app.tandemforactual.ui.feature.activity.sortActivitySearchIndices
import app.tandemforactual.ui.feature.activity.toSuggestionFacts
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The database finds exactly the transactions the in-memory search finds, splits and shown names included. */
@RunWith(RobolectricTestRunner::class)
class ActivitySearchSpecYardstickTest {
    private val payees =
        mapOf(
            "p-cafe" to "Café du Monde",
            "p-market" to "Whole Foods Market",
            "p-landlord" to "Harbor Realty",
            "p-employer" to "Northwind Payroll",
            "p-savings-transfer" to "Transfer: Rainy Day Savings",
        )
    private val accounts = mapOf("checking" to "Everyday Checking", "savings" to "Rainy Day Savings", "mortgage" to "Home Loan")
    private val categories = mapOf("food" to "Groceries", "fun" to "Entertainment", "rent" to "Rent", "salary" to "Salary")
    private val groupOf = ActivityCategoryGroup("usual", "Usual Bills")
    private val groups = mapOf("food" to groupOf, "rent" to groupOf, "salary" to ActivityCategoryGroup("income", "Income"))
    private val missing = MissingNames("No payee", "No account", "Deleted payee", "Deleted account", "Deleted category")
    private val transferPayees = setOf("p-savings-transfer")
    private val offBudget = setOf("mortgage")
    private val remap = mapOf("fun" to "food")

    @Test
    fun theDatabaseFindsWhatTheInMemorySearchFindsForQueriesAndFilters() =
        onBudget { repository ->
            val records = inMemoryRecords(repository)
            val names = names(repository)
            var checked = 0
            for ((query, filters) in cases()) {
                val searchFilters = filters.map { (field, value) -> ActivitySearchFilter(field, value, value.asUiText()) }
                val prepared = prepareActivitySearch(query, searchFilters)
                val inMemory = prepared.takeUnless { query.isBlank() && searchFilters.isEmpty() }
                val expected = findActivitySearchMatches(records, inMemory).map { records[it].recordId }
                assertEquals(expected, walk(repository, activitySearchSpec(prepared, names)), "query '$query' filters $filters")
                checked += 1
            }
            assertTrue(checked > 40)
        }

    @Test
    fun everySortReadsTheRowsInTheOrderTheInMemorySortGivesWithEqualDatesAndAmounts() =
        onBudget { repository ->
            val records = inMemoryRecords(repository)
            val visible = findActivitySearchMatches(records, null)
            for (sort in ActivitySortOrder.entries) {
                val expected = sortActivitySearchIndices(visible, records, sort).map { records[it].recordId }
                val order = activitySearchOrder(sort, names(repository)).build(repository, BUDGET)
                val found = mutableListOf<String>()
                var after: BudgetRecordEntity? = null
                do {
                    val page = repository.searchActivityRows(BUDGET, ActivitySearchSpec(), order, wanted = 4, after = after, size = 3)
                    found += page.rows.map { it.recordId }
                    after = page.next
                } while (after != null)
                assertEquals(expected, found, "sort $sort")
            }
        }

    @Test
    fun theSuggestionsAndQuickFiltersFromTheDatabaseEqualThoseFromTheRecords() =
        onBudget { repository ->
            val receipts = setOf("paycheck", "cafe")
            val records = inMemoryRecords(repository).withReceipts(receipts)
            val facts =
                repository
                    .readSearchFacts(BUDGET, transferPayees, offBudget, receipts)
                    .toSuggestionFacts(names(repository))
            assertEquals(records.toSuggestionFacts(), facts)

            fun keys(filters: List<ActivitySearchFilter>) = filters.map { it.field to it.value }
            assertEquals(keys(activityQuickFilters(records)), keys(activityQuickFilters(facts)))
            val queries =
                listOf("caf", "trip", "2026-10", "oct", "uncat", "check", "market", "sav", "income", "clear", "transfer", "receipt", "#t")
            for (query in queries) {
                assertEquals(
                    keys(activitySearchSuggestions(query, records)),
                    keys(activitySearchSuggestions(query, facts)),
                    "query '$query'",
                )
            }
        }

    private suspend fun countingSet(repository: LocalBudgetRepository) =
        CountingRecordSet(
            repository.findRecords(BUDGET, "category"),
            repository.findRecords(BUDGET, "category_group"),
            repository.findRecords(BUDGET, "payee"),
            repository.findRecords(BUDGET, "account"),
        )

    private suspend fun inMemoryRecords(repository: LocalBudgetRepository): List<ActivitySearchRecord> {
        val stored =
            repository.database
                .budgetRecordDao()
                .observeSearchableTransactions(BUDGET)
                .first()
        return buildSearchActivityRecords(
            stored,
            accounts,
            payees,
            categories,
            groups,
            missing,
            searchCounting(stored, countingSet(repository), CountingOptions()),
            offBudget,
            remap,
            transferPayees,
        )
    }

    private suspend fun names(repository: LocalBudgetRepository) =
        ActivitySearchNames(
            payees,
            accounts,
            categories,
            groups.mapValues { ActivitySearchGroup(it.value.groupId, it.value.groupName) },
            ActivitySearchFallbacks("No payee", "Deleted payee", "No account", "Deleted account", "Uncategorized", "Deleted category"),
            offBudget,
            transferPayees,
            remap,
            countingSources = countingSet(repository).sources(),
        )

    private suspend fun walk(
        repository: LocalBudgetRepository,
        spec: ActivitySearchSpec,
    ): List<String?> {
        val found = mutableListOf<String?>()
        var after: BudgetRecordEntity? = null
        do {
            val page = repository.searchActivityRows(BUDGET, spec, ActivityScanOrder("date"), wanted = 4, after = after, size = 3)
            found += page.rows.map { it.recordId }
            after = page.next
        } while (after != null)
        return found
    }

    private fun cases() = textCases() + filterCases()

    private fun textCases(): List<Pair<String, List<Pair<ActivitySearchField, String>>>> =
        listOf(
            "" to emptyList(),
            "cafe" to emptyList(),
            "CAFÉ" to emptyList(),
            "market" to emptyList(),
            "no payee" to emptyList(),
            "check" to emptyList(),
            "entertain" to emptyList(),
            "usual" to emptyList(),
            "zzz" to emptyList(),
            "12.00" to emptyList(),
            "2026-10-03" to emptyList(),
            "2026-10" to emptyList(),
            "date: 2026-10-03" to emptyList(),
            "date: nonsense" to emptyList(),
            "10/03/2026" to emptyList(),
            "tag:Trip" to emptyList(),
            "weekly" to emptyList(),
            "istanbul" to emptyList(),
        )

    private fun filterCases(): List<Pair<String, List<Pair<ActivitySearchField, String>>>> =
        listOf(
            "" to listOf(ActivitySearchField.ACCOUNT to "Rainy Day Savings"),
            "" to listOf(ActivitySearchField.ACCOUNT to "savings"),
            "" to listOf(ActivitySearchField.CATEGORY to "entertainment"),
            "" to listOf(ActivitySearchField.CATEGORY_GROUP to "usual"),
            "" to listOf(ActivitySearchField.CATEGORY_GROUP_IN to "usual"),
            "" to listOf(ActivitySearchField.PAYEE_IN to "p-cafe,p-market"),
            "" to listOf(ActivitySearchField.CATEGORY_IN to "food,fun"),
            "" to listOf(ActivitySearchField.ACCOUNT_IN to "checking"),
            "" to listOf(ActivitySearchField.CATEGORY_NOT_IN to "food"),
            "" to listOf(ActivitySearchField.ACCOUNT_NOT_IN to "checking"),
            "" to listOf(ActivitySearchField.PAYEE_CONTAINS to "whole"),
            "" to listOf(ActivitySearchField.NOTES_CONTAIN to "cafe"),
            "" to listOf(ActivitySearchField.ANY_CONTAINS to "market"),
            "" to listOf(ActivitySearchField.TAG to "Trip"),
            "" to listOf(ActivitySearchField.TAG_SET to "Trip #Tax"),
            "" to listOf(ActivitySearchField.DATE_MONTH to "2026-10"),
            "" to listOf(ActivitySearchField.DATE_ON to "2026-10-03"),
            "" to listOf(ActivitySearchField.DATE_RANGE to "2026-09-01..2026-10-02"),
            "" to listOf(ActivitySearchField.DATE_MONTH_OF_YEAR to "10"),
            "" to listOf(ActivitySearchField.DATE_MONTH_DAY to "10-03"),
            "" to listOf(ActivitySearchField.OUTFLOW_AT_LEAST to "10000"),
            "" to listOf(ActivitySearchField.OUTFLOW_IS to "1200"),
            "" to listOf(ActivitySearchField.INFLOW_AT_MOST to "20000"),
            "" to listOf(ActivitySearchField.INFLOW_IS to "oops"),
            "" to listOf(ActivitySearchField.CLEARED to ""),
            "" to listOf(ActivitySearchField.UNCLEARED to ""),
            "" to listOf(ActivitySearchField.RECONCILED to ""),
            "" to listOf(ActivitySearchField.UNAPPROVED to ""),
            "market" to listOf(ActivitySearchField.CATEGORY_NOT_IN to "fun", ActivitySearchField.OUTFLOW_AT_LEAST to "500"),
            "uncat" to emptyList(),
            "deleted" to emptyList(),
            "no account" to emptyList(),
            "balloon" to emptyList(),
            "harbor" to emptyList(),
            "75.00" to emptyList(),
            "" to listOf(ActivitySearchField.TRANSFER to ""),
            "" to listOf(ActivitySearchField.CATEGORY to "groceries"),
            "" to listOf(ActivitySearchField.PAYEE_IN to "p-market"),
            "" to listOf(ActivitySearchField.TAG_SET to "Trip"),
            "" to listOf(ActivitySearchField.PAYEE_CONTAINS to "gone"),
            "" to listOf(ActivitySearchField.HAS_RECEIPT to ""),
            "" to listOf(ActivitySearchField.ACCOUNT to "Deleted account"),
            "" to listOf(ActivitySearchField.ACCOUNT to "No account"),
            "" to listOf(ActivitySearchField.CATEGORY to "Uncategorized"),
            "" to listOf(ActivitySearchField.CATEGORY to "deleted category"),
            "" to listOf(ActivitySearchField.CATEGORY to "uncategorized", ActivitySearchField.ACCOUNT to "Everyday Checking"),
            "" to listOf(ActivitySearchField.INCOME to ""),
            "" to listOf(ActivitySearchField.SPENDING to ""),
            "" to listOf(ActivitySearchField.INCOME to "", ActivitySearchField.SPENDING to ""),
            "market" to listOf(ActivitySearchField.SPENDING to ""),
            "pay" to listOf(ActivitySearchField.INCOME to "", ActivitySearchField.OUTFLOW_AT_LEAST to "100"),
        )

    private fun onBudget(block: suspend (LocalBudgetRepository) -> Unit): Unit =
        runBlocking {
            val database = newDatabase()
            try {
                block(seedOwnedBudget(database, records()))
            } finally {
                database.close()
            }
        }

    private fun records(): List<RemoteBudgetRecord> =
        listOf(
            row("cafe", "2026-10-05", -450, "p-cafe", "checking", "food", "Café du Monde #Trip", cleared = true),
            row("cafe-notes", "2026-10-05", -450, "p-market", "checking", "food", "CAFE again"),
            row("cafe-second", "2026-10-05", -450, "p-cafe", "savings", "food", "second coffee"),
            row("istanbul", "2026-10-03", -25_000, null, "checking", "fun", "ISTANBUL trip #Trip #Tax"),
            row("hotel", "2026-10-03", -12_000, "p-landlord", "savings", "rent", "ISTANBUL hotel #Trip", reconciled = true),
            row("shop", "2026-10-02", -1_200, "p-market", "checking", "food", "weekly shop"),
            row("refund", "2026-10-02", 1_200, "p-market", "checking", "food", null, approved = false),
            row("rent", "2026-10-01", -90_000, "p-landlord", "savings", "rent", null),
            row("move", "2026-10-01", -10_000, "p-savings-transfer", "checking", null, "to savings"),
            row("loan", "2026-09-30", -7_500, "p-landlord", "mortgage", null, "balloon payment"),
            row("sept", "2026-09-30", -800, null, "checking", null, "#Tax receipt", matched = true),
            row("bonus", "2026-09-15", 15_000, "p-gone", "checking", "fun", "Bonus café #Trip"),
            row("orphan", "2026-09-10", -300, "p-market", "closed", "retired", "old account"),
            row("nodate", null, -100, "p-cafe", "savings", "food", "undated"),
            row("noamount", "2026-08-01", null, "p-cafe", "checking", "food", "no amount yet"),
            row("old", "2025-10-03", -500, "p-cafe", "savings", "food", null),
            row("trip", "2026-10-04", -9_000, "p-market", "checking", null, "Weekend away #Trip", parent = true, lines = TRIP_PARTS),
            row("trip/a", "2026-10-04", -6_000, "p-market", "checking", "food", "Hotel for the weekend", parentId = "trip"),
            row("trip/b", "2026-10-04", -3_000, "p-market", "checking", "fun", "Dinner", parentId = "trip"),
            row("lone", "2026-10-06", -2_000, "p-cafe", "checking", null, "Lone split", parent = true),
            row("paycheck", "2026-10-01", 250_000, "p-employer", "checking", "salary", "October pay"),
            row("gift", "2026-09-20", 5_000, null, "checking", null, "Birthday gift"),
        ) + budgetRecords()

    private fun budgetRecords(): List<RemoteBudgetRecord> =
        listOf(
            "account" to """{"id":"checking","name":"Everyday Checking"}""",
            "account" to """{"id":"savings","name":"Rainy Day Savings"}""",
            "account" to """{"id":"mortgage","name":"Home Loan","offbudget":true}""",
            "category_group" to """{"id":"usual","name":"Usual Bills"}""",
            "category_group" to """{"id":"income","name":"Income","is_income":true}""",
            "category" to """{"id":"food","name":"Groceries","cat_group":"usual"}""",
            "category" to """{"id":"fun","name":"Entertainment","cat_group":"usual"}""",
            "category" to """{"id":"rent","name":"Rent","cat_group":"usual"}""",
            "category" to """{"id":"salary","name":"Salary","cat_group":"income","is_income":true}""",
            "payee" to """{"id":"p-savings-transfer","name":"Transfer: Rainy Day Savings","transfer_acct":"savings"}""",
        ).map { (type, body) ->
            val id = Regex(""""id":"([^"]+)"""").find(body)!!.groupValues[1]
            RemoteBudgetRecord(BUDGET, type, id, "revision-1", body, "generation-1")
        }

    private fun row(
        id: String,
        date: String?,
        amount: Long?,
        payee: String?,
        account: String,
        category: String?,
        notes: String?,
        cleared: Boolean? = null,
        reconciled: Boolean? = null,
        approved: Boolean? = null,
        matched: Boolean? = null,
        parent: Boolean = false,
        parentId: String? = null,
        lines: List<String> = emptyList(),
    ): RemoteBudgetRecord {
        val fields =
            listOfNotNull(
                """"id":"$id"""",
                amount?.let { """"amount":$it""" },
                notes?.let { """"notes":"$it"""" },
                if (parent) """"isParent":true""" else null,
                parentId?.let { """"parentId":"$it"""" },
                lines.takeIf { it.isNotEmpty() }?.joinToString(",", """"subtransactions":[""", "]") { """{"id":"$it"}""" },
                cleared?.let { """"cleared":$it""" },
                reconciled?.let { """"reconciled":$it""" },
                approved?.let { """"approved":$it""" },
                matched?.let { """"matched":$it""" },
            )
        return RemoteBudgetRecord(
            budgetId = BUDGET,
            recordType = "transaction",
            recordId = id,
            revision = "revision-1",
            bodyJson = "{" + fields.joinToString(",") + "}",
            generation = "generation-1",
            recordDate = date,
            accountId = account,
            categoryId = category,
            payeeId = payee,
            amountMinor = amount,
        )
    }

    private companion object {
        const val BUDGET = "budget-1"
        val TRIP_PARTS = listOf("trip/a", "trip/b")
    }
}
