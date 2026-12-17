package app.tandemforactual.data.actual

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ActualCategoryEditsTest {
    private val month = "2026-11"

    @Test
    fun categoriesFollowActual() {
        val f = editsFixture()
        val bills = f.id("category_groups", "Bills")
        val everyday = f.id("category_groups", "Everyday")
        val archive = f.id("category_groups", "Archive")
        val income = f.id("category_groups", "Income")
        val groceries = f.id("categories", "Groceries")
        val dining = f.id("categories", "Dining")
        val salary = f.id("categories", "Income")
        val group = f.edits.createCategoryGroup(" Travel ", false)
        f.rejects("Category group names must be between 1 and 100 characters") { createCategoryGroup(" ", false) }
        f.rejects("A category group with this name already exists") { createCategoryGroup("travel", false) }
        val flights = f.edits.createCategory(group, "Flights")
        val hotels = f.edits.createCategory(group, "Hotels")
        assertTrue((f.one("SELECT sort_order FROM categories WHERE id = ?", hotels)!!["sort_order"] as Number).toDouble() < 16384.0)
        f.rejects("Choose an active category group") { createCategory(archive, "x") }
        f.rejects("A category with this name already exists in that group") { createCategory(group, " flights ") }
        f.edits.renameCategory(flights, "Air")
        f.edits.renameCategory(flights, "Air")
        f.rejects("Category does not exist in this budget") { renameCategory("missing", "x") }

        f.managesTheGroup(group, bills)

        f.rejects("Category does not exist in this budget") { manageCategory("missing", "hide", null, null) }
        f.edits.manageCategory(flights, "hide", null, null)
        f.edits.manageCategory(flights, "show", null, null)
        f.edits.manageCategory(hotels, "move", flights, null)
        f.edits.manageCategory(hotels, "move", null, group)
        f.rejects("Choose a different category position") { manageCategory(hotels, "move", hotels, null) }
        f.rejects("Choose a category in the same group") { manageCategory(hotels, "move", groceries, null) }
        f.rejects("Choose a visible category group in this budget") { manageCategory(hotels, "move", null, archive) }
        f.rejects("Income categories must stay in an income group") { manageCategory(hotels, "move", null, income) }
        f.rejects(
            "A category moved to another group starts at the end of that group",
        ) { manageCategory(hotels, "move", groceries, everyday) }
        f.edits.manageCategory(hotels, "move", null, everyday)
        assertEquals(everyday, f.one("SELECT cat_group FROM categories WHERE id = ?", hotels)!!["cat_group"])

        f.edits.setBudgetAmount(flights, month, 700)
        f.edits.setBudgetAmount(dining, month, 10_500)
        f.rejects("Choose a different category in this budget") { deleteCategory(flights, flights) }
        f.rejects("Choose a different category in this budget") { deleteCategory(flights, "missing") }
        f.rejects("Transactions can only move to a category of the same type") { deleteCategory(flights, salary) }
        f.edits.deleteCategory("missing", null)
        f.edits.deleteCategory(flights, dining)
        assertEquals(11_200L, f.category(month, dining).value("budgeted"))
        assertEquals(dining, f.one("SELECT transferId FROM category_mapping WHERE id = ?", flights)!!["transferId"])
        f.edits.deleteCategory(hotels, null)

        f.deletesAGroupMovingItsCategories(groceries, salary)
        f.edits.manageCategoryGroup(group, "delete", null, null)
        assertEquals(1L, f.one("SELECT tombstone FROM category_groups WHERE id = ?", group)!!["tombstone"])
    }

    @Test
    fun theLastIncomeGroupCannotBeDeleted() {
        val f = editsFixture()
        val income = f.id("category_groups", "Income")
        f.rejects("A budget needs at least one income category group") { manageCategoryGroup(income, "delete", null, null) }
        assertEquals(0L, f.one("SELECT tombstone FROM category_groups WHERE id = ?", income)!!["tombstone"])

        val extra = f.edits.createCategoryGroup("Side income", true)
        f.edits.manageCategoryGroup(income, "delete", null, null)
        assertEquals(1L, f.one("SELECT tombstone FROM category_groups WHERE id = ?", income)!!["tombstone"])
        f.rejects("A budget needs at least one income category group") { manageCategoryGroup(extra, "delete", null, null) }
    }

    @Test
    fun budgetsWithoutAnIncomeGroupStillOpen() {
        for (name in listOf("parity-envelope", "parity-tracking")) {
            val f = editsFixture(name)
            f.db.execute("UPDATE category_groups SET tombstone = 1 WHERE is_income = 1")
            f.db.execute("UPDATE categories SET tombstone = 1 WHERE is_income = 1")
            assertEquals(0L, f.month(month).value("totalIncome"))
        }
    }

    private fun BudgetEditsFixture.managesTheGroup(
        group: String,
        bills: String,
    ) {
        rejects("Category group does not exist in this budget") { manageCategoryGroup("missing", "hide", null, null) }
        edits.manageCategoryGroup(group, "rename", " Trips ", null)
        rejects("Category group names must be between 1 and 100 characters") { manageCategoryGroup(group, "rename", null, null) }
        rejects("A category group with this name already exists") { manageCategoryGroup(group, "rename", "bills", null) }
        edits.manageCategoryGroup(group, "hide", null, null)
        edits.manageCategoryGroup(group, "show", null, null)
        edits.manageCategoryGroup(group, "move", null, bills)
        rejects("Choose a different category group position") { manageCategoryGroup(group, "move", null, group) }
        rejects("Choose a category group in this budget") { manageCategoryGroup(group, "move", null, "missing") }
    }

    private fun BudgetEditsFixture.deletesAGroupMovingItsCategories(
        groceries: String,
        salary: String,
    ) {
        val doomed = edits.createCategoryGroup("Doomed", false)
        val inside = edits.createCategory(doomed, "Inside")
        rejects(
            "Choose a category outside this group with the same income type",
        ) { manageCategoryGroup(doomed, "delete", null, inside) }
        rejects(
            "Choose a category outside this group with the same income type",
        ) { manageCategoryGroup(doomed, "delete", null, salary) }
        rejects("Choose a category outside this group with the same income type") {
            manageCategoryGroup(doomed, "delete", null, "missing")
        }
        edits.manageCategoryGroup(doomed, "delete", null, groceries)
        assertEquals(1L, one("SELECT tombstone FROM categories WHERE id = ?", inside)!!["tombstone"])
    }

    @Test
    fun hiddenCategoriesTakeWhatADeleteMoves() {
        val f = editsFixture()
        val stash = f.edits.createCategoryGroup("Stash", false)
        val kept = f.edits.createCategory(stash, "Kept")
        f.edits.manageCategory(kept, "hide", null, null)
        f.edits.manageCategoryGroup(stash, "hide", null, null)
        val doomed = f.edits.createCategoryGroup("Doomed", false)
        val inside = f.edits.createCategory(doomed, "Inside")
        val alone = f.edits.createCategory(doomed, "Alone")
        f.edits.setBudgetAmount(inside, month, 300)
        f.edits.setBudgetAmount(alone, month, 200)

        f.edits.deleteCategory(alone, kept)
        assertEquals(200L, f.edits.getBudget(month, kept))
        f.edits.manageCategoryGroup(doomed, "delete", null, kept)
        assertEquals(500L, f.edits.getBudget(month, kept))
        assertEquals(kept, f.one("SELECT transferId FROM category_mapping WHERE id = ?", inside)!!["transferId"])
        val gone = f.edits.createCategory(f.id("category_groups", "Bills"), "Gone")
        f.rejects("Choose a different category in this budget") { deleteCategory(gone, inside) }
    }
}
