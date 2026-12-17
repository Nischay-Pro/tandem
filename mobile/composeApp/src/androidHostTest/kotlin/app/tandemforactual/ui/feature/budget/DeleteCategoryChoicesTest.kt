package app.tandemforactual.ui.feature.budget

import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.data.store.RecordUsage
import app.tandemforactual.ui.core.state.LiveCategoryGroupSummary
import app.tandemforactual.ui.core.state.LiveCategorySummary
import app.tandemforactual.ui.core.state.SelectorItem
import app.tandemforactual.ui.core.usage.UsageState
import app.tandemforactual.ui.feature.budget.components.CategoryRecordsView
import app.tandemforactual.ui.feature.budget.components.DeleteDestination
import app.tandemforactual.ui.feature.budget.components.deleteDestinationChoices
import app.tandemforactual.ui.feature.budget.components.deleteDestinations
import app.tandemforactual.ui.feature.budget.components.deleteNeedsTransfer
import app.tandemforactual.ui.feature.budget.components.liveDestinationId
import app.tandemforactual.ui.feature.budget.components.monthCategoryLayout
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject

class DeleteCategoryChoicesTest {
    private val bills = LiveCategoryGroupSummary("bills", "Bills", listOf(category("rent", "Rent", 0)))
    private val food = LiveCategoryGroupSummary("food", "Food", listOf(category("eat", "Eating out", 0), category("shop", "Groceries", 0)))
    private val income = LiveCategoryGroupSummary("income", "Income", listOf(category("pay", "Salary", 0)), isIncome = true)
    private val bonus = LiveCategoryGroupSummary("bonus", "Bonus", listOf(category("extra", "Extra", 0)), isIncome = true)
    private val groups = listOf(bills, food, income, bonus)

    @Test
    fun onlyACategoryWithSomethingToMoveAsksWhereItGoes() {
        assertNull(deleteNeedsTransfer(UsageState.Checking))
        assertTrue(deleteNeedsTransfer(UsageState.Unavailable) == true)
        assertTrue(deleteNeedsTransfer(UsageState.Ready(RecordUsage(transactions = 2))) == true)
        assertTrue(deleteNeedsTransfer(UsageState.Ready(RecordUsage(budgetedMonths = 1))) == true)
        assertFalse(deleteNeedsTransfer(UsageState.Ready(RecordUsage(rules = 3))) == true)
    }

    @Test
    fun destinationsAreGroupedMarkedWhenHiddenAndNeverOfferLeavingThingsUnassigned() {
        val (values, choiceGroups) =
            deleteDestinationChoices(
                listOf(
                    DeleteDestination("Bills", "rent", "Rent", 120_00, hidden = false, groupHidden = false),
                    DeleteDestination("Bills", "old", "Old rent", null, hidden = true, groupHidden = false),
                    DeleteDestination("Stash", "kept", "Kept", null, hidden = false, groupHidden = true),
                ),
            ) { "$it (hidden)" }
        assertEquals(
            listOf(SelectorItem("rent", "Rent", 120_00), SelectorItem("old", "Old rent (hidden)"), SelectorItem("kept", "Kept (hidden)")),
            values,
        )
        assertEquals(listOf("Bills", "Stash (hidden)"), choiceGroups.map { it.title })
        assertEquals(listOf("rent", "old"), choiceGroups.first().items.map { it.id })
        assertTrue(choiceGroups.all { it.searchByTitle })
    }

    @Test
    fun aDeletedGroupMovesToCategoriesOfTheOtherGroupsOfTheSameKind() {
        fun destinations(group: LiveCategoryGroupSummary) =
            deleteDestinations(groups, records(), group.isIncome, group.id, null).map { it.groupName to it.id }

        assertEquals(listOf("Food" to "eat", "Food" to "shop"), destinations(bills))
        assertEquals(listOf("Bonus" to "extra"), destinations(income))
        assertTrue(deleteDestinations(listOf(bills), records(), isIncome = false, "bills", null).isEmpty())
    }

    @Test
    fun hiddenCategoriesAndHiddenGroupsAreOfferedAsActualsMobileAppOffersThem() {
        val records =
            records(
                categories =
                    listOf(
                        record("rent", "Rent", """{"cat_group":"bills"}"""),
                        record("old", "Old rent", """{"cat_group":"bills","hidden":true}"""),
                        record("kept", "Kept", """{"cat_group":"stash"}"""),
                        record("gone", "Gone", """{"cat_group":"stash","hidden":true}"""),
                        record("tomb", "Tomb", """{"cat_group":"bills","hidden":true,"deleted":true}"""),
                        record("queued", "Queued", """{"cat_group":"bills","hidden":true}"""),
                        record("side", "Side", """{"cat_group":"perks","hidden":true}"""),
                    ),
                groups =
                    listOf(
                        record("stash", "Stash", """{"hidden":true,"is_income":false}"""),
                        record("perks", "Perks", """{"hidden":true,"isIncome":true}"""),
                        record("shown", "Shown", """{"hidden":false}"""),
                    ),
                deleted = setOf("queued"),
            )

        val forRent = deleteDestinations(groups, records, isIncome = false, excludeGroupId = null, excludeCategoryId = "rent")
        assertEquals(
            listOf(
                DeleteDestination("Bills", "old", "Old rent", null, hidden = true, groupHidden = false),
                DeleteDestination("Food", "eat", "Eating out", 0, hidden = false, groupHidden = false),
                DeleteDestination("Food", "shop", "Groceries", 0, hidden = false, groupHidden = false),
                DeleteDestination("Stash", "kept", "Kept", null, hidden = false, groupHidden = true),
                DeleteDestination("Stash", "gone", "Gone", null, hidden = true, groupHidden = true),
            ),
            forRent,
        )
        assertEquals(
            listOf("extra", "side"),
            deleteDestinations(groups, records, isIncome = true, excludeGroupId = "income", excludeCategoryId = null).map { it.id },
        )
        assertEquals(
            listOf("eat", "shop"),
            deleteDestinations(groups, records.showing("stash"), isIncome = false, excludeGroupId = "bills", excludeCategoryId = null)
                .map { it.id },
        )
    }

    @Test
    fun hiddenOnesKeepActualsOrderAndShowTheirBalance() {
        val month =
            Json.parseToJsonElement(
                """
                {"categoryGroups":[
                  {"id":"stash","categories":[{"id":"gone","balance":-5},{"id":"kept","balance":40}]},
                  {"id":"bills","categories":[{"id":"old","balance":7},{"id":"rent"},{}]},
                  {"id":"food","categories":[{"id":"eat"},{"id":"shop"}]},
                  "junk",
                  {"categories":"none"}
                ]}
                """.trimIndent(),
            ) as JsonObject
        val layout = monthCategoryLayout(month)
        assertEquals(listOf("stash", "bills", "food"), layout.groupOrder)
        assertEquals(mapOf("gone" to -5L, "kept" to 40L, "old" to 7L), layout.balances)
        val records =
            CategoryRecordsView(
                listOf(
                    record("old", "Old rent", """{"cat_group":"bills","hidden":true}"""),
                    record("kept", "Kept", """{"cat_group":"stash"}"""),
                    record("gone", "Gone", """{"cat_group":"stash","hidden":true}"""),
                    record("new", "New", """{"cat_group":"bills","hidden":true}"""),
                ),
                listOf(record("stash", "Stash", """{"hidden":true}""")),
                emptyMap(),
                emptyMap(),
                emptySet(),
                layout,
            )

        assertEquals(
            listOf(
                DeleteDestination("Stash", "gone", "Gone", -5, hidden = true, groupHidden = true),
                DeleteDestination("Stash", "kept", "Kept", 40, hidden = false, groupHidden = true),
                DeleteDestination("Bills", "old", "Old rent", 7, hidden = true, groupHidden = false),
                DeleteDestination("Bills", "rent", "Rent", 0, hidden = false, groupHidden = false),
                DeleteDestination("Bills", "new", "New", null, hidden = true, groupHidden = false),
            ),
            deleteDestinations(groups, records, isIncome = false, excludeGroupId = "food", excludeCategoryId = null),
        )
        assertTrue(monthCategoryLayout(null).categoryOrder.isEmpty())
    }

    @Test
    fun aChoiceASyncDeletedIsDroppedSoItsAskedForAgain() {
        val offered = listOf(DeleteDestination("Food", "eat", "Eating out", 0, hidden = false, groupHidden = false))
        assertEquals("eat", liveDestinationId(offered, "eat"))
        assertNull(liveDestinationId(offered, "gone"))
        assertNull(liveDestinationId(offered, null))
    }

    private fun records(
        categories: List<BudgetRecordEntity> = emptyList(),
        groups: List<BudgetRecordEntity> = emptyList(),
        deleted: Set<String> = emptySet(),
    ) = CategoryRecordsView(categories, groups, mapOf("old" to true), emptyMap(), deleted, monthCategoryLayout(null))

    private fun CategoryRecordsView.showing(groupId: String) =
        CategoryRecordsView(categoryRecords, groupRecords, categoryHidden, mapOf(groupId to false), deletedCategoryIds, layout)

    private fun record(
        id: String,
        name: String,
        json: String,
    ) = BudgetRecordEntity(
        budgetId = "b",
        recordType = "category",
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

    private fun category(
        id: String,
        name: String,
        balance: Long,
    ) = LiveCategorySummary(id, name, assignedMinor = 0, activityMinor = 0, balanceMinor = balance)
}
