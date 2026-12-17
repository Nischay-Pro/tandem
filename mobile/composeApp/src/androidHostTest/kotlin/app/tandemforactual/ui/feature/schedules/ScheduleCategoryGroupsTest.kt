package app.tandemforactual.ui.feature.schedules

import app.tandemforactual.data.database.BudgetRecordEntity
import kotlin.test.Test
import kotlin.test.assertEquals

class ScheduleCategoryGroupsTest {
    @Test
    fun categoriesSitUnderTheirGroupsInBudgetOrder() {
        val categories =
            listOf(
                record("category", "phone", "Phone", 2.0, """{"group":"bills"}"""),
                record("category", "rent", "Rent", 1.0, """{"cat_group":"bills"}"""),
                record("category", "food", "Groceries", 1.0, """{"group_id":"living"}"""),
                record("category", "loose", "Loose", 1.0, """{"group":"gone"}"""),
                record("category", "nameless", null, 1.0, """{"group":"living"}"""),
            )
        val groups =
            listOf(
                record("category-group", "living", "Living", 2.0),
                record("category-group", "bills", "Bills", 1.0),
                record("category-group", "empty", "Empty", 3.0),
                record("category-group", "unnamed", null, 4.0),
            )
        val result = scheduleCategoryGroups(categories, groups)
        assertEquals(listOf("Bills", "Living"), result.map { it.title })
        assertEquals(listOf("rent", "phone"), result[0].items.map { it.id })
        assertEquals(listOf("food"), result[1].items.map { it.id })
        assertEquals("schedule-group:bills", result[0].key)
    }

    private fun record(
        type: String,
        id: String,
        name: String?,
        sortOrder: Double,
        body: String = "{}",
    ) = BudgetRecordEntity(
        budgetId = "b",
        recordType = type,
        recordId = id,
        remoteJson = body,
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
        sortOrder = sortOrder,
    )
}
