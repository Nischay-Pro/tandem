package app.tandemforactual.data.actual

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ActualBudgetMonthEditsTest {
    private val today = EDITS_TODAY
    private val month = "2026-11"

    @Test
    fun budgetPlanningFollowsActual() {
        val f = editsFixture()
        val groceries = f.id("categories", "Groceries")
        val dining = f.id("categories", "Dining")
        val salary = f.id("categories", "Salary")
        val income = f.id("categories", "Income")
        f.edits.setBudgetAmount(groceries, month, 50_000)
        f.edits.setBudgetAmount(f.id("categories", "Old category"), month, 1)
        assertEquals(50_000L, f.category(month, groceries).value("budgeted"))
        f.edits.setBudgetAmount(dining, month, -2_500)
        assertEquals(-2_500L, f.category(month, dining).value("budgeted"))
        f.edits.setBudgetAmount(dining, month, 0)
        f.rejects("Enter a budget amount up to 1,000,000,000 major units") { setBudgetAmount(groceries, month, -100_000_000_001) }
        f.rejects("Category does not exist in this budget") { setBudgetAmount("missing", month, 1) }
        f.rejects("No budget exists for month: 1990-01") { setBudgetAmount(groceries, "1990-01", 1) }

        f.edits.setBudgetCarryover(dining, month, true)
        assertEquals(true, f.category("2027-03", dining).value("carryover"))
        f.edits.setBudgetCarryover(dining, month, false)
        f.rejects("Choose a category in this budget month") { setBudgetCarryover("missing", month, true) }
        f.rejects("No budget exists for month: 1990-01") { setBudgetCarryover(dining, "1990-01", true) }

        f.edits.copyBudgetMonth("2026-12")
        assertEquals(50_000L, f.category("2026-12", groceries).value("budgeted"))
        f.rejects("Choose a valid budget month") { copyBudgetMonth("2026-13") }
        f.rejects("Choose a valid budget month") { copyBudgetMonth("0001-01") }

        f.edits.applyBudgetTemplate("2027-01", listOf(groceries to 1_000L, dining to 2_000L))
        assertEquals(2_000L, f.category("2027-01", dining).value("budgeted"))
        f.rejects("Choose a valid budget month") { applyBudgetTemplate("bad", listOf(groceries to 1L)) }
        f.rejects("Choose a template with 1 to 500 categories") { applyBudgetTemplate(month, emptyList()) }
        f.rejects(
            "The template contains an invalid category amount",
        ) { applyBudgetTemplate(month, listOf(groceries to 1L, groceries to 2L)) }
        f.rejects("The template contains an invalid category amount") { applyBudgetTemplate(month, listOf(" " to 1L)) }
        f.rejects("The template contains an invalid category amount") { applyBudgetTemplate(month, listOf(groceries to -1L)) }
        f.rejects("A template category is no longer active in this month") { applyBudgetTemplate(month, listOf("missing" to 1L)) }

        f.holdsMoneyForNextMonth()

        f.edits.setBudgetAmount(dining, month, 5_000)
        f.edits.setBudgetAmount(groceries, month, 500_000)
        f.edits.moveMoney(month, groceries, dining, 500)
        assertEquals(5_500L, f.category(month, dining).value("budgeted"))
        f.rejects("Enter a positive move amount up to 1,000,000,000 major units") { moveMoney(month, groceries, dining, 0) }
        f.rejects("Choose two different categories") { moveMoney(month, dining, dining, 1) }
        f.rejects("Choose categories in this budget month") { moveMoney(month, "missing", dining, 1) }
        f.rejects("Move money between categories of the same type") { moveMoney(month, salary, income, 1) }
        f.rejects("The source category does not have enough available money") { moveMoney(month, dining, groceries, 999_999_999) }
        f.rejects("No budget exists for month: 1990-01") { moveMoney("1990-01", dining, groceries, 1) }
    }

    @Test
    fun trackingBudgetsSetAmountsButNeitherHoldNorMoveMoney() {
        val tracking = editsFixture("parity-tracking")
        val trackingGroceries = tracking.id("categories", "Groceries")
        tracking.edits.setBudgetAmount(trackingGroceries, month, 7)
        assertEquals(7L, tracking.category(month, trackingGroceries).value("budgeted"))
        tracking.rejects("Hold for next month is only available in an envelope budget") { holdBudgetForNextMonth(month, 1) }
        tracking.rejects("Money can only be moved in an envelope budget") {
            moveMoney(month, trackingGroceries, tracking.id("categories", "Dining"), 1)
        }
        tracking.db.execute("DELETE FROM transactions")
        tracking.edits.setBudgetAmount(trackingGroceries, month, 8)
    }

    @Test
    fun movingMoneyCannotExceedTheDestinationAmountLimit() {
        val f = editsFixture()
        val groceries = f.id("categories", "Groceries")
        val dining = f.id("categories", "Dining")
        f.edits.setBudgetAmount(groceries, month, MAX_BUDGET_AMOUNT_MINOR)
        f.edits.setBudgetAmount(dining, month, MAX_BUDGET_AMOUNT_MINOR)

        f.rejects("The destination category would exceed the maximum budget amount") {
            moveMoney(month, groceries, dining, 1)
        }

        assertEquals(MAX_BUDGET_AMOUNT_MINOR, f.category(month, dining).value("budgeted"))
    }

    @Test
    fun copyLastMonthCopiesOnlyThePreviousMonthsVisibleExpenseRows() {
        val f = editsFixture()
        val groceries = f.id("categories", "Groceries")
        val dining = f.edits.createCategory(f.id("category_groups", "Everyday"), "Fresh")
        val power = f.id("categories", "Electricity")
        val misc = f.edits.createCategory(f.id("category_groups", "Everyday"), "Hidden")
        f.edits.manageCategory(misc, "hide", null, null)
        val old = f.id("categories", "Old category")
        val income = f.id("categories", "Income")
        f.edits.setBudgetAmount(groceries, month, 40_000)
        f.edits.setBudgetAmount(power, month, 0)
        f.edits.setBudgetAmount(misc, month, 1_000)
        f.edits.setBudgetAmount(old, month, 2_000)
        f.edits.setBudgetAmount(income, month, 3_000)
        f.edits.setBudgetAmount(dining, "2026-12", 7_000)
        f.edits.setBudgetAmount(power, "2026-12", 5_000)
        f.edits.setBudgetAmount(misc, "2026-12", 9)

        val planned = f.db.copiedBudgets("2026-12")
        assertEquals(40_000L, planned[groceries])
        assertEquals(0L, planned[power])
        assertTrue(listOf(dining, misc, old, income).none { it in planned })

        f.edits.copyBudgetMonth("2026-12")

        val decemberSql = "SELECT amount FROM zero_budgets WHERE month = 202612 AND category = ?"

        fun december(category: String) = f.one(decemberSql, category)?.get("amount")
        assertEquals(40_000L, december(groceries))
        assertEquals(7_000L, december(dining))
        assertEquals(0L, december(power))
        assertEquals(9L, december(misc))
        assertNull(december(old))
        assertNull(december(income))

        val tracking = editsFixture("parity-tracking")
        val trackingIncome = tracking.id("categories", "Income")
        tracking.edits.setBudgetAmount(trackingIncome, month, 6_000)
        tracking.edits.copyBudgetMonth("2026-12")
        assertEquals(
            6_000L,
            tracking.one("SELECT amount FROM reflect_budgets WHERE month = 202612 AND category = ?", trackingIncome)?.get("amount"),
        )
    }

    @Test
    fun budgetMonthsExtendPastTheLatestAmountUpToSixtyMonthsAhead() {
        val f = editsFixture()
        val groceries = f.id("categories", "Groceries")

        fun lastMonth() =
            ActualBudgetReader(f.db)
                .read(today)
                .records
                .filter { it.type == "budget-month" }
                .maxOf { it.id }
        assertEquals("2027-10", lastMonth())
        f.rejects("No budget exists for month: 2027-11") { setBudgetAmount(groceries, "2027-11", 1) }

        f.edits.setBudgetAmount(groceries, "2027-10", 1_000)
        assertEquals("2027-12", lastMonth())
        f.edits.setBudgetAmount(groceries, "2027-12", 1_000)
        assertEquals("2028-02", lastMonth())

        f.edits.setBudget("2031-07", groceries, 1_000)
        assertEquals("2031-09", lastMonth())
        f.edits.setBudget("2031-10", groceries, 1_000)
        assertEquals("2031-10", lastMonth())
        assertEquals("2031-11", f.edits.createdMonths().last())

        f.edits.setBudget("2031-10", groceries, 0)
        f.edits.setBudget("2031-07", groceries, 0)
        assertEquals("2028-02", lastMonth())
    }

    @Test
    fun actual2611BudgetMonthsStopTwelveMonthsAhead() {
        val f = editsFixture(release = ActualRelease.ACTUAL_26_11)
        val groceries = f.id("categories", "Groceries")

        fun lastMonth(release: ActualRelease) =
            ActualBudgetReader(f.db) { release }
                .read(today)
                .records
                .filter { it.type == "budget-month" }
                .maxOf { it.id }
        f.edits.setBudgetAmount(groceries, "2027-10", 1_000)
        assertEquals("2027-10", lastMonth(ActualRelease.ACTUAL_26_11))
        assertEquals("2027-11", f.edits.createdMonths().last())
        f.rejects("No budget exists for month: 2027-11") { setBudgetAmount(groceries, "2027-11", 1) }
        assertEquals("2027-12", lastMonth(ActualRelease.ACTUAL_26_12))
    }

    @Test
    fun movingMoneyAddsActualsReassignedNoteToTheMonth() {
        val f = editsFixture()
        val groceries = f.id("categories", "Groceries")
        val dining = f.id("categories", "Dining")
        f.edits.setBudgetAmount(groceries, month, 500_000)
        f.edits.setBudgetAmount(dining, month, 500_000)
        f.edits.moveMoney(month, groceries, dining, 500)
        assertEquals(
            "- Reassigned 5.00 from Groceries → Dining on November 21",
            f.one("SELECT note FROM notes WHERE id = ?", "budget-$month")?.get("note"),
        )
        f.edits.moveMoney(month, dining, groceries, 123_456)
        assertEquals(
            "- Reassigned 5.00 from Groceries → Dining on November 21\n- Reassigned 1,234.56 from Dining → Groceries on November 21",
            f.one("SELECT note FROM notes WHERE id = ?", "budget-$month")?.get("note"),
        )
    }

    @Test
    fun aBudgetRowWithATextMonthIsSkipped() {
        val f = editsFixture()
        val groceries = f.id("categories", "Groceries")
        val before = f.category(month, groceries)
        f.db.execute("INSERT INTO zero_budgets (id, month, category, amount, carryover) VALUES ('bad', 'soon', ?, 999, 'x')", groceries)
        assertEquals(before, f.category(month, groceries))
    }

    @Test
    fun incomeCarryoverIsAllowedAndReplacesTheManualHold() {
        val f = editsFixture()
        val income = f.id("categories", "Income")
        f.edits.holdBudgetForNextMonth(month, 1_000)
        f.edits.setBudgetCarryover(income, month, true)
        assertEquals(0L, f.month(month).value("forNextMonth"))
        assertEquals(0L, f.month(month).value("heldByHand"))
        assertEquals(true, f.category(month, income).value("carryover"))
        assertEquals(1L, f.one("SELECT carryover FROM zero_budgets WHERE month = 202703 AND category = ?", income)?.get("carryover"))
        assertEquals(
            "N:202703",
            f
                .one(
                    "SELECT value FROM messages_crdt WHERE dataset = 'zero_budgets' AND row = ? AND column = 'month'",
                    "202703-$income",
                )?.get("value"),
        )
        assertNull(
            f.one(
                "SELECT 1 AS x FROM messages_crdt WHERE dataset IN ('zero_budgets', 'reflect_budgets') AND column = 'month' AND row LIKE ? AND value LIKE 'S:%'",
                "%-$income",
            ),
        )
        f.edits.setBudgetCarryover(income, month, false)
        assertEquals(0L, f.one("SELECT carryover FROM zero_budgets WHERE month = 202703 AND category = ?", income)?.get("carryover"))

        val tracking = editsFixture("parity-tracking")
        val trackingIncome = tracking.id("categories", "Income")
        tracking.edits.setBudgetCarryover(trackingIncome, month, true)
        assertEquals(
            1L,
            tracking.one("SELECT carryover FROM reflect_budgets WHERE month = 202611 AND category = ?", trackingIncome)?.get("carryover"),
        )
    }

    @Test
    fun disablingTheAutomaticHoldTurnsOffEveryIncomeCategoryForThatMonthOnly() {
        val f = editsFixture()
        val income = f.id("categories", "Income")
        val bonus = f.edits.createCategory(f.one("SELECT cat_group FROM categories WHERE id = ?", income)!!["cat_group"] as String, "Bonus")
        f.edits.setBudgetCarryover(income, month, true)

        f.edits.resetIncomeCarryover("2026-12")

        assertEquals(true, f.category(month, income).value("carryover"))
        assertEquals(false, f.category("2026-12", income).value("carryover"))
        assertEquals(true, f.category("2027-01", income).value("carryover"))
        assertEquals(0L, f.one("SELECT carryover FROM zero_budgets WHERE month = 202612 AND category = ?", bonus)?.get("carryover"))
        assertNull(f.one("SELECT carryover FROM zero_budgets WHERE month = 202701 AND category = ?", bonus))
        f.rejects("Choose a valid budget month") { resetIncomeCarryover("x") }
    }

    @Test
    fun switchingTheBudgetTypeKeepsEachTypesAmounts() {
        val f = editsFixture()
        val groceries = f.id("categories", "Groceries")
        f.edits.setBudgetAmount(groceries, month, 40_000)

        f.edits.setBudgetType("tracking")
        assertTrue(f.edits.tracking())
        assertEquals("tracking", f.one("SELECT value FROM preferences WHERE id = 'budgetType'")?.get("value"))
        f.edits.setBudgetAmount(groceries, month, 7_000)
        assertEquals(7_000L, f.category(month, groceries).value("budgeted"))
        assertEquals(
            7_000L,
            f.one("SELECT amount FROM reflect_budgets WHERE month = 202611 AND category = ?", groceries)?.get("amount"),
        )

        f.edits.setBudgetType("envelope")
        assertFalse(f.edits.tracking())
        assertEquals(40_000L, f.category(month, groceries).value("budgeted"))
        f.rejects("Choose an envelope or tracking budget") { setBudgetType("report") }
    }

    private fun BudgetEditsFixture.holdsMoneyForNextMonth() {
        val ready = month(month).value("toBudget") as Long
        edits.holdBudgetForNextMonth(month, 1_000)
        assertEquals(1_000L, month(month).value("forNextMonth"))
        edits.holdBudgetForNextMonth(month, 2_000)
        assertEquals(3_000L, month(month).value("forNextMonth"))
        edits.holdBudgetForNextMonth(month, ready + 5_000)
        assertEquals(ready, month(month).value("forNextMonth"))
        assertEquals(0L, month(month).value("toBudget"))
        rejects("There is no money ready to assign to hold") { holdBudgetForNextMonth(month, 1) }
        rejects("Enter a positive amount to hold for next month") { holdBudgetForNextMonth(month, 0) }
        rejects("Choose a valid budget month") { holdBudgetForNextMonth("x", 1) }
        edits.resetBudgetHold(month)
        assertEquals(0L, month(month).value("forNextMonth"))
        rejects("Choose a valid budget month") { resetBudgetHold("x") }
    }
}
