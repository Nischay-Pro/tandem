package app.tandemforactual.ui.feature.activity

import androidx.compose.foundation.layout.Column
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.tandemforactual.data.counting.CountingOptions
import app.tandemforactual.data.counting.FlowKind
import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.data.database.SearchableBudgetTransaction
import app.tandemforactual.ui.core.format.MissingNames
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.search.ActivitySearchField
import app.tandemforactual.ui.core.search.ActivitySearchFilter
import app.tandemforactual.ui.core.search.findActivitySearchMatches
import app.tandemforactual.ui.core.search.prepareActivitySearch
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.CountingRecordSet
import app.tandemforactual.ui.core.state.forSearch
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.feature.activity.components.ActivitySearchFilterChips
import app.tandemforactual.ui.feature.activity.components.ActivitySearchSuggestions
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.activity_search_category_group
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ActivityCategoryGroupFilterTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private fun entity(
        id: String,
        name: String,
        body: String,
    ) = BudgetRecordEntity(
        budgetId = "b",
        recordType = "x",
        recordId = id,
        remoteJson = body,
        remoteRevision = "1",
        localJson = null,
        localDeleted = false,
        remoteDeleted = false,
        syncGeneration = "g",
        recordDate = null,
        accountId = null,
        categoryId = null,
        payeeId = null,
        amountMinor = null,
        budgetMonth = null,
        displayName = name,
    )

    private val categoryEntities =
        listOf(
            entity("rent", "Rent", """{"group":"bills"}"""),
            entity("power", "Power", """{"cat_group":"bills"}"""),
            entity("salary", "Salary", """{"group_id":"income"}"""),
            entity("bonus", "Bonus", """{"is_income":true}"""),
        )

    private val groupEntities =
        listOf(
            entity("bills", "Bills", "{}"),
            entity("income", "Income", """{"is_income":true}"""),
        )

    private val groups = activityCategoryGroups(categoryEntities, groupEntities)

    private fun transaction(
        id: String,
        category: String?,
        amount: Long,
        isParent: Boolean = false,
        transfer: Boolean = false,
    ) = SearchableBudgetTransaction(
        recordId = id,
        recordDate = "2026-03-14",
        accountId = "bank",
        categoryId = category,
        payeeId = if (transfer) "to-savings" else "shop",
        amountMinor = amount,
        notes = null,
        cleared = null,
        reconciled = null,
        approved = null,
        matched = null,
        transfer = transfer,
        isParent = isParent,
        splitJson = """{"subtransactions":[{"id":"split-rent"},{"id":"split-power"}]}""".takeIf { isParent },
    )

    private val transactions =
        listOf(
            transaction("split", null, -9_000, isParent = true),
            transaction("split-rent", "rent", -6_000),
            transaction("split-power", "power", -3_000),
            transaction("refund", "power", 500),
            transaction("pay", "salary", 300_000),
            transaction("gift", null, 2_000),
            transaction("move", null, 4_000, transfer = true),
            transaction("bonus", "bonus", 1_000),
        )

    private val records =
        buildSearchActivityRecords(
            records = transactions,
            accounts = mapOf("bank" to "Bank"),
            payees = mapOf("shop" to "Shop"),
            categories = mapOf("rent" to "Rent", "power" to "Power", "salary" to "Salary", "bonus" to "Bonus"),
            categoryGroups = groups,
            missing = MissingNames("No payee", "No account", "Deleted payee", "Deleted account", "Deleted category"),
            counted = searchCounting(transactions, recordSet(categoryEntities), CountingOptions()),
        )

    private fun recordSet(
        categories: List<BudgetRecordEntity>,
        savings: String = "{}",
    ) = CountingRecordSet(
        categories = categories,
        groups = groupEntities,
        payees = listOf(entity("to-savings", "Savings", """{"transfer_acct":"savings"}""")),
        accounts = listOf(entity("bank", "Bank", "{}"), entity("savings", "Savings", savings)),
    )

    private fun matching(vararg filters: ActivitySearchFilter): List<String?> =
        findActivitySearchMatches(records, prepareActivitySearch("", filters.toList())).map { records[it].recordId }

    private fun filter(
        field: ActivitySearchField,
        value: String = "",
    ) = ActivitySearchFilter(field, value, uiText(Res.string.activity_search_category_group, value))

    @Test
    fun categoriesKnowTheirGroup() {
        assertEquals(ActivityCategoryGroup("bills", "Bills"), groups["rent"])
        assertEquals(ActivityCategoryGroup("bills", "Bills"), groups["power"])
        assertEquals(ActivityCategoryGroup("income", "Income"), groups["salary"])
        assertEquals(ActivityCategoryGroup(null, ""), groups["bonus"])
        assertTrue(activityCategoryGroups(listOf(entity("bad", "Bad", "not json")), emptyList()).isEmpty())
    }

    @Test
    fun aGroupFilterFindsEverySplitPartInItsCategories() {
        assertEquals(listOf("split-rent", "split-power", "refund"), matching(filter(ActivitySearchField.CATEGORY_GROUP, "bills")))
        assertEquals(listOf("split-rent", "split-power", "refund"), matching(filter(ActivitySearchField.CATEGORY_GROUP, "BILLS")))
        assertEquals(listOf("pay"), matching(filter(ActivitySearchField.CATEGORY_GROUP_IN, "income,elsewhere")))
        assertEquals(listOf("split-rent", "pay"), matching(filter(ActivitySearchField.CATEGORY_IN, "rent,salary")))
        assertEquals(7, matching(filter(ActivitySearchField.PAYEE_IN, "shop,to-savings,other")).size)
        assertTrue(matching(filter(ActivitySearchField.ACCOUNT_IN, "cash,card")).isEmpty())
    }

    @Test
    fun uncategorizedFindsOnlyRowsCountingSaysNeedACategory() {
        assertEquals(listOf("gift"), matching(filter(ActivitySearchField.CATEGORY, "Uncategorized")))
        assertEquals(listOf("split-rent"), matching(filter(ActivitySearchField.CATEGORY, "Rent")))
        assertEquals(listOf("split-power", "refund"), matching(filter(ActivitySearchField.CATEGORY, "power")))
    }

    @Test
    fun incomeAndSpendingCountAsTheMoneyFlowReportDoes() {
        assertEquals(listOf("pay", "gift", "bonus"), matching(filter(ActivitySearchField.INCOME)))
        assertEquals(listOf("split-rent", "split-power", "refund"), matching(filter(ActivitySearchField.SPENDING)))
    }

    @Test
    fun spendingFollowsTheWhatCountsChoices() {
        val hiddenPower =
            categoryEntities.map {
                if (it.recordId ==
                    "power"
                ) {
                    entity("power", "Power", """{"cat_group":"bills","hidden":true}""")
                } else {
                    it
                }
            }
        val counted = searchCounting(transactions, recordSet(hiddenPower), CountingOptions(hiddenCategoriesInSpending = false))
        assertEquals(
            listOf("split-rent"),
            counted.kinds
                .filterValues { it == FlowKind.SPENDING }
                .keys
                .toList(),
        )
        val everything = searchCounting(transactions, recordSet(hiddenPower), CountingOptions())
        assertEquals(setOf("split-rent", "split-power", "refund"), everything.kinds.filterValues { it == FlowKind.SPENDING }.keys)
    }

    @Test
    fun contributionsCountAsSpendingOnlyWhileTheirSwitchIsOn() {
        val rows = transactions + transaction("contribution", "rent", -2_000, transfer = true)
        val offBudget = recordSet(categoryEntities, savings = """{"offbudget":true}""")

        fun spending(options: CountingOptions) =
            searchCounting(rows, offBudget, options).kinds.filterValues { it == FlowKind.SPENDING }.keys

        assertEquals(setOf("split-rent", "split-power", "refund", "contribution"), spending(CountingOptions()))
        assertEquals(setOf("split-rent", "split-power", "refund"), spending(CountingOptions(offBudgetTransfersAsSpending = false)))
    }

    @Test
    fun onlyTheSpendingSwitchesReachSearch() {
        val netWorthOff =
            CountingOptions(retirementInNetWorth = false, cryptoInNetWorth = false, investmentsInNetWorth = false, debtsInNetWorth = false)
        assertEquals(CountingOptions(), netWorthOff.forSearch())
        val spendingOff = CountingOptions(offBudgetTransfersAsSpending = false, hiddenCategoriesInSpending = false)
        assertEquals(spendingOff, spendingOff.copy(debtsInNetWorth = false).forSearch())
    }

    @Test
    fun typingAGroupNameOffersItsFilterAndChoosingItAddsAChip() {
        val state = AppState()
        val suggestions = activitySearchSuggestions("bil", records)
        val group = suggestions.single { it.field == ActivitySearchField.CATEGORY_GROUP }
        assertEquals("bills", group.value)
        assertFalse(activitySearchSuggestions("zzz", records).any { it.field == ActivitySearchField.CATEGORY_GROUP })
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                Column {
                    ActivitySearchFilterChips(state.activitySearchFilters) {}
                    ActivitySearchSuggestions(state, "bil", emptyList(), suggestions) {}
                }
            }
        }

        composeTestRule.onNodeWithText("Category group is: Bills").performClick()

        composeTestRule.onAllNodesWithText("Category group is: Bills").assertCountEquals(2)
        assertEquals(listOf(group), state.activitySearchFilters)
    }

    @Test
    fun everySuggestionShowsInFullWithoutAScrollOfItsOwn() {
        val suggestions = activitySearchSuggestions("bil", records)
        assertTrue(suggestions.size >= 4)
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                Column {
                    ActivitySearchSuggestions(AppState(), "bil", emptyList(), suggestions) {}
                }
            }
        }

        composeTestRule.onAllNodes(hasScrollAction()).assertCountEquals(0)
        val cards = composeTestRule.onAllNodes(hasClickAction())
        cards.assertCountEquals(suggestions.size)
        suggestions.indices.forEach { position ->
            val card = cards[position].assertIsDisplayed().fetchSemanticsNode()
            assertEquals(card.size.height.toFloat(), card.boundsInRoot.height)
        }
    }
}
