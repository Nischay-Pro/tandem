package app.tandemforactual.ui

import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.ui.app.routes.CategoryPickerLabels
import app.tandemforactual.ui.app.routes.categoryPickerModel
import app.tandemforactual.ui.core.state.LiveBudgetMonthSummary
import app.tandemforactual.ui.core.state.LiveCategoryGroupSummary
import app.tandemforactual.ui.core.state.LiveCategorySummary
import app.tandemforactual.ui.core.state.SelectorItem
import app.tandemforactual.ui.core.state.TransactionItem
import kotlin.test.Test
import kotlin.test.assertEquals

class CategoryPickerModelTest {
    private val labels = CategoryPickerLabels("Uncategorized", "Recent", "Other")

    private fun record(
        type: String,
        id: String,
        name: String,
        json: String = "{}",
    ) = BudgetRecordEntity(
        budgetId = "b",
        recordType = type,
        recordId = id,
        remoteJson = json,
        remoteRevision = "r",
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

    private val categories =
        listOf(
            record("category", "food", "Food"),
            record("category", "rent", "Rent"),
            record("category", "old", "Old", """{"hidden":true}"""),
            record("category", "deleted", "Deleted", """{"deleted":true}"""),
            record("category", "pay", "Paycheck"),
        )
    private val groups =
        listOf(record("category-group", "bills", "Bills"), record("category-group", "in", "Income", """{"is_income":true}"""))
    private val month =
        LiveBudgetMonthSummary(
            toBudgetMinor = 0,
            incomeAvailableMinor = null,
            totalBudgetedMinor = null,
            totalSpentMinor = null,
            groups =
                listOf(
                    LiveCategoryGroupSummary(
                        "bills",
                        "Bills",
                        listOf(LiveCategorySummary("rent", "Rent", 0, 0, 0), LiveCategorySummary("food", "Food", 0, 0, 0)),
                    ),
                    LiveCategoryGroupSummary("in", "Income", listOf(LiveCategorySummary("pay", "Paycheck", 0, 0, 0)), isIncome = true),
                ),
        )
    private val recent = listOf(TransactionItem("Shop", "Food", "", -1, "S", categoryId = "food"))

    @Test
    fun listsTheMonthsSpendingCategoriesFirstWithRecentOnesAtTheTop() {
        val model = categoryPickerModel(true, false, month, categories, groups, recent, labels)
        assertEquals(listOf("", "food", "rent", "pay"), model.values.map { it.id })
        assertEquals(listOf("Recent", "Bills", "Income"), model.groups.map { it.title })
        assertEquals(listOf(SelectorItem("food", "Food", 0)), model.groups.first().items)
        assertEquals(listOf("Food", "Rent"), model.groups[1].items.map { it.label })
        assertEquals(listOf(SelectorItem("bills", "Bills")), model.categoryGroups)
    }

    @Test
    fun spendingCategoriesShowWhatTheyHaveAndRecentOnesArePinned() {
        val funded =
            month.copy(
                groups =
                    listOf(
                        LiveCategoryGroupSummary(
                            "bills",
                            "Bills",
                            listOf(LiveCategorySummary("rent", "Rent", 0, 0, 120_00), LiveCategorySummary("food", "Food", 0, 0, -5_00)),
                        ),
                        LiveCategoryGroupSummary(
                            "in",
                            "Income",
                            listOf(LiveCategorySummary("pay", "Paycheck", 0, 0, 900_00)),
                            isIncome = true,
                        ),
                    ),
            )
        val spending = categoryPickerModel(true, false, funded, categories, groups, recent, labels)
        assertEquals(listOf(null, -5_00L, 120_00L, null), spending.values.map { it.balanceMinor })
        assertEquals(listOf(true, false, false), spending.groups.map { it.pinned })
        assertEquals(listOf(false, true, true), spending.groups.map { it.searchByTitle })

        val income = categoryPickerModel(true, true, funded, categories, groups, emptyList(), labels)
        assertEquals(listOf(null, -5_00L, 120_00L, null), income.values.map { it.balanceMinor })
    }

    @Test
    fun incomeListsTheIncomeGroupsFirstAndSpendingStillFollowsForARefund() {
        val income = categoryPickerModel(true, true, month, categories, groups, recent, labels)
        assertEquals(listOf("Recent", "Income", "Bills"), income.groups.map { it.title })
        assertEquals(listOf("", "food", "rent", "pay"), income.values.map { it.id })
        assertEquals(listOf(SelectorItem("in", "Income")), income.categoryGroups)

        val spending = categoryPickerModel(true, false, month, categories, groups, recent, labels)
        assertEquals(listOf("Recent", "Bills", "Income"), spending.groups.map { it.title })
        assertEquals(listOf(SelectorItem("bills", "Bills")), spending.categoryGroups)
    }

    @Test
    fun recentCategoriesAreNotFilteredByTheTypeOfTheEntry() {
        val salary = listOf(TransactionItem("Employer", "Paycheck", "", 1, "E", categoryId = "pay"))
        val spending = categoryPickerModel(true, false, month, categories, groups, salary, labels)
        assertEquals(listOf(SelectorItem("pay", "Paycheck")), spending.groups.first().items)
        val income = categoryPickerModel(true, true, month, categories, groups, recent, labels)
        assertEquals(listOf(SelectorItem("food", "Food", 0)), income.groups.first().items)
    }

    @Test
    fun aTransferCanGoInASpendingOrAnIncomeCategory() {
        val model = categoryPickerModel(true, null, month, categories, groups, emptyList(), labels)
        assertEquals(listOf("", "food", "rent", "pay"), model.values.map { it.id })
        assertEquals(listOf(null, 0L, 0L, null), model.values.map { it.balanceMinor })
        assertEquals(listOf("Bills", "Income"), model.groups.map { it.title })

        val stored = categoryPickerModel(true, null, null, categories, groups, emptyList(), labels)
        assertEquals(listOf("bills", "in"), stored.categoryGroups.map { it.id })
    }

    @Test
    fun doesNotOfferDeletedGroupsWhenFallingBackToStoredGroups() {
        val deletedGroup = record("category-group", "deleted", "Deleted group", """{"deleted":true}""")
        val model = categoryPickerModel(true, false, null, categories, groups + deletedGroup, emptyList(), labels)

        assertEquals(listOf(SelectorItem("bills", "Bills")), model.categoryGroups)
    }

    @Test
    fun fallsBackToStoredCategoriesAndGroupsWithoutAMonth() {
        val model = categoryPickerModel(true, true, null, categories, groups, emptyList(), labels)
        assertEquals(listOf("", "food", "rent", "pay"), model.values.map { it.id })
        assertEquals(listOf(SelectorItem("in", "Income")), model.categoryGroups)
        assertEquals(6, categoryPickerModel(false, false, null, categories, groups, recent, labels).values.size)
    }

    @Test
    fun keepsLazyListKeysUniqueWhenAGroupIsNamedRecent() {
        val recentNamedGroup =
            LiveCategoryGroupSummary(
                "recent-group",
                "Recent",
                listOf(LiveCategorySummary("food", "Food", 0, 0, 0)),
            )
        val model = categoryPickerModel(true, false, month.copy(groups = listOf(recentNamedGroup)), categories, groups, recent, labels)

        assertEquals(listOf("Recent", "Recent"), model.groups.map { it.title })
        assertEquals(listOf("section:recent", "category-group:recent-group"), model.groups.map { it.key })
    }
}
