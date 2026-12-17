package app.tandemforactual.ui

import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.ui.core.state.LiveCategoryGroupSummary
import app.tandemforactual.ui.core.state.LiveCategorySummary
import app.tandemforactual.ui.core.state.NamedItem
import app.tandemforactual.ui.core.state.allCategoryGroups
import app.tandemforactual.ui.core.state.categoriesInGroup
import app.tandemforactual.ui.core.state.nameChanged
import app.tandemforactual.ui.core.state.nameClash
import app.tandemforactual.ui.core.state.recordCategoriesInGroup
import app.tandemforactual.ui.core.state.recordCategoryGroupId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class BudgetNameConflictsTest {
    private fun record(
        id: String,
        name: String,
        json: String,
        localDeleted: Boolean = false,
    ) = BudgetRecordEntity(
        budgetId = "b",
        recordType = "category",
        recordId = id,
        remoteJson = json,
        remoteRevision = "r",
        localJson = null,
        localDeleted = localDeleted,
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
    ) = LiveCategorySummary(id, name, 0, 0, 0)

    private val food = LiveCategoryGroupSummary("food", "Food", listOf(category("coffee", "Coffee")))

    private val records =
        listOf(
            record("coffee", "Coffee", """{"cat_group":"food"}"""),
            record("snacks", "Snacks", """{"cat_group":"food","hidden":true}"""),
            record("bills", "Rent", """{"group":"home","hidden":true}"""),
            record("gone", "Tea", """{"cat_group":"food","hidden":true,"deleted":true}"""),
            record("dropped", "Juice", """{"cat_group":"food","hidden":true}""", localDeleted = true),
        )

    @Test
    fun namesClashTrimmedAndIgnoringCase() {
        val existing = listOf(NamedItem("coffee", "Coffee"))
        assertEquals("coffee", nameClash("  cOFFEE ", existing)?.id)
        assertNull(nameClash("Coffee beans", existing))
        assertNull(nameClash("   ", existing))
        assertNull(nameClash("coffee", existing, selfId = "coffee"))
    }

    @Test
    fun aGroupHoldsItsVisibleAndHiddenCategoriesOnly() {
        val names = categoriesInGroup("food", listOf(food), records).map { it.name }
        assertEquals(listOf("Coffee", "Snacks"), names)
        assertEquals("snacks", nameClash("snacks", categoriesInGroup("food", listOf(food), records))?.id)
        assertNull(nameClash("Rent", categoriesInGroup("food", listOf(food), records)))
        assertEquals(listOf("Rent"), categoriesInGroup("home", emptyList(), records).map { it.name })
    }

    @Test
    fun savedCategoriesCanIncludeVisibleOnes() {
        assertEquals(listOf("Coffee", "Snacks"), recordCategoriesInGroup("food", records, hiddenOnly = false).map { it.name })
        assertEquals("food", recordCategoryGroupId("coffee", records))
        assertNull(recordCategoryGroupId("missing", records))
    }

    @Test
    fun groupNamesComeFromEveryGroupOnce() {
        val groupRecords =
            listOf(
                record("food", "Food (old name)", "{}"),
                record("savings", "Savings", """{"hidden":true}"""),
            )
        val names = allCategoryGroups(listOf(food), groupRecords).map { it.name }
        assertEquals(listOf("Food", "Savings"), names)
        assertEquals("savings", nameClash("SAVINGS", allCategoryGroups(listOf(food), groupRecords))?.id)
    }

    @Test
    fun aNameCountsAsChangedOnlyWhenItDiffersBeyondSurroundingSpaces() {
        assertFalse(nameChanged("Bills", "Bills"))
        assertFalse(nameChanged("  Bills ", "Bills"))
        assertTrue(nameChanged("bills", "Bills"))
        assertTrue(nameChanged("Bills and rent", "Bills"))
    }
}
