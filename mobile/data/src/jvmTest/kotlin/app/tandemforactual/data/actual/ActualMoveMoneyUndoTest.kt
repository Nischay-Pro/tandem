package app.tandemforactual.data.actual

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class ActualMoveMoneyUndoTest {
    private val month = "2026-11"

    private fun BudgetEditsFixture.note() = one("SELECT note FROM notes WHERE id = ?", "budget-$month")?.get("note")

    private fun BudgetEditsFixture.code(block: ActualBudgetEdits.() -> Unit) = assertFailsWith<ActualEditException> { edits.block() }.code

    @Test
    fun undoRestoresBothAssignedAmountsWhenTheSourceHasNothingLeft() {
        val f = editsFixture()
        val household = f.id("categories", "Groceries")
        val car = f.id("categories", "Dining")
        f.edits.setBudgetAmount(household, month, 500_000)
        f.edits.setBudgetAmount(car, month, 0)
        val carBefore = -(f.category(month, car).value("balance") as Long) - 8_600
        f.edits.setBudgetAmount(car, month, carBefore)
        assertEquals(-8_600L, f.category(month, car).value("balance"))
        f.edits.setMonthNote(month, "Paid rent early")
        val available = f.category(month, household).value("balance") as Long
        f.edits.moveMoney(month, household, car, available)
        assertEquals(0L, f.category(month, household).value("balance"))
        assertEquals(MOVE_SOURCE_SHORT, f.code { moveMoney(month, car, household, available) })

        f.edits.undoMoveMoney(month, MovedMoney(household, car, available, 500_000, carBefore))

        assertEquals(500_000L, f.category(month, household).value("budgeted"))
        assertEquals(carBefore, f.category(month, car).value("budgeted"))
        assertEquals("Paid rent early", f.note())
    }

    @Test
    fun undoRemovesOnlyTheLastMatchingReassignedLine() {
        val f = editsFixture()
        val groceries = f.id("categories", "Groceries")
        val dining = f.id("categories", "Dining")
        f.edits.setBudgetAmount(groceries, month, 500_000)
        f.edits.setBudgetAmount(dining, month, 500_000)
        f.edits.moveMoney(month, groceries, dining, 500)
        f.edits.moveMoney(month, dining, groceries, 700)
        f.edits.moveMoney(month, groceries, dining, 500)

        f.edits.undoMoveMoney(month, MovedMoney(groceries, dining, 500, 500_200, 499_800))

        assertEquals(
            """
            - Reassigned 5.00 from Groceries → Dining on November 21
            - Reassigned 7.00 from Dining → Groceries on November 21
            """.trimIndent(),
            f.note(),
        )
        assertEquals(500_200L, f.category(month, groceries).value("budgeted"))
        assertEquals(499_800L, f.category(month, dining).value("budgeted"))

        f.edits.undoMoveMoney(month, MovedMoney(groceries, dining, 900, 1, 2))
        assertEquals(
            """
            - Reassigned 5.00 from Groceries → Dining on November 21
            - Reassigned 7.00 from Dining → Groceries on November 21
            """.trimIndent(),
            f.note(),
        )
        f.edits.undoMoveMoney(month, MovedMoney(dining, groceries, 700, 3, 4))
        f.edits.undoMoveMoney(month, MovedMoney(groceries, dining, 500, 5, 6))
        assertEquals("", f.note())
    }

    @Test
    fun undoWithoutAMonthNoteOnlyRestoresTheAmounts() {
        val f = editsFixture()
        val groceries = f.id("categories", "Groceries")
        val dining = f.id("categories", "Dining")
        f.db.execute("DELETE FROM notes WHERE id = ?", "budget-$month")
        f.edits.undoMoveMoney(month, MovedMoney(groceries, dining, 500, 1_000, 2_000))
        assertEquals(1_000L, f.category(month, groceries).value("budgeted"))
        assertEquals(2_000L, f.category(month, dining).value("budgeted"))
        assertNull(f.note())
    }

    @Test
    fun undoRefusesMissingCategoriesAndAmountsActualCannotHold() {
        val f = editsFixture()
        val groceries = f.id("categories", "Groceries")
        val dining = f.id("categories", "Dining")
        f.rejects("Choose a valid budget month") { undoMoveMoney("2026-13", MovedMoney(groceries, dining, 1, 0, 0)) }
        assertEquals(MOVE_CATEGORY_MISSING, f.code { undoMoveMoney(month, MovedMoney("missing", dining, 1, 0, 0)) })
        assertEquals(MOVE_CATEGORY_MISSING, f.code { undoMoveMoney(month, MovedMoney(groceries, "missing", 1, 0, 0)) })
        val tooLarge = MAX_BUDGET_AMOUNT_MINOR + 1
        f.rejects(BUDGET_AMOUNT_TOO_LARGE) { undoMoveMoney(month, MovedMoney(groceries, dining, 1, tooLarge, 0)) }
        f.rejects(BUDGET_AMOUNT_TOO_LARGE) { undoMoveMoney(month, MovedMoney(groceries, dining, 1, 0, -tooLarge)) }
    }

    @Test
    fun moveRefusalsCarryTheRuleThatFailed() {
        val f = editsFixture()
        val groceries = f.id("categories", "Groceries")
        val dining = f.id("categories", "Dining")
        val salary = f.id("categories", "Salary")
        val income = f.id("categories", "Income")
        assertEquals(MOVE_CATEGORY_MISSING, f.code { moveMoney(month, groceries, "missing", 1) })
        assertEquals(MOVE_TYPE_MISMATCH, f.code { moveMoney(month, salary, income, 1) })
        assertEquals(MOVE_SOURCE_SHORT, f.code { moveMoney(month, dining, groceries, 999_999_999) })
        f.edits.setBudgetAmount(groceries, month, MAX_BUDGET_AMOUNT_MINOR)
        f.edits.setBudgetAmount(dining, month, MAX_BUDGET_AMOUNT_MINOR)
        assertEquals(MOVE_OVER_LIMIT, f.code { moveMoney(month, groceries, dining, 1) })
    }

    @Test
    fun aMoveIntoToBudgetWritesActualsLineAndItsUndoRemovesIt() {
        val f = editsFixture()
        val groceries = f.id("categories", "Groceries")
        f.db.execute("DELETE FROM notes WHERE id = ?", "budget-$month")
        f.edits.setBudgetAmount(groceries, month, 1_000)
        f.edits.moveMoney(month, groceries, ACTUAL_TO_BUDGET_ID, 3_000, "$30.00")
        assertEquals(-2_000L, f.category(month, groceries).value("budgeted"))
        assertEquals("- Reassigned $30.00 from Groceries → To Budget on November 21", f.note())

        f.edits.undoMoveMoney(month, MovedMoney(groceries, ACTUAL_TO_BUDGET_ID, 3_000, 1_000, 0, "$30.00"))
        assertEquals(1_000L, f.category(month, groceries).value("budgeted"))
        assertEquals("", f.note())

        f.edits.moveMoney(month, groceries, ACTUAL_TO_BUDGET_ID, 3_000)
        f.edits.undoMoveMoney(month, MovedMoney(groceries, ACTUAL_TO_BUDGET_ID, 3_000, 1_000, 0, "$30.00"))
        assertEquals("", f.note())
    }

    @Test
    fun aMoveOutOfToBudgetWritesNoNoteAndMovesNoMoreThanToBudgetHasLikeActual() {
        val f = editsFixture()
        val groceries = f.id("categories", "Groceries")
        f.db.execute("DELETE FROM notes WHERE id = ?", "budget-$month")
        f.edits.setBudgetAmount(groceries, month, 1_000)
        f.edits.moveMoney(month, groceries, ACTUAL_TO_BUDGET_ID, 3_000)
        f.db.execute("DELETE FROM notes WHERE id = ?", "budget-$month")
        val available = maxOf(f.month(month).value("toBudget") as Long, 0L)

        f.edits.moveMoney(month, ACTUAL_TO_BUDGET_ID, groceries, available + 700, "$99.00")
        assertEquals(-2_000L + available, f.category(month, groceries).value("budgeted"))
        f.edits.moveMoney(month, ACTUAL_TO_BUDGET_ID, groceries, 500)
        assertEquals(-2_000L + available, f.category(month, groceries).value("budgeted"))
        assertNull(f.note())

        f.edits.setMonthNote(month, "- Reassigned $5.00 from To Budget → Groceries on November 21")
        f.edits.undoMoveMoney(month, MovedMoney(ACTUAL_TO_BUDGET_ID, groceries, 500, 0, -2_000, "$5.00"))
        assertEquals(-2_000L, f.category(month, groceries).value("budgeted"))
        assertEquals("- Reassigned $5.00 from To Budget → Groceries on November 21", f.note())
    }

    @Test
    fun movesToBudgetCannotLeaveTheBudgetLimitsOrUseMissingCategories() {
        val f = editsFixture()
        val groceries = f.id("categories", "Groceries")
        assertEquals(MOVE_CATEGORY_MISSING, f.code { moveMoney(month, ACTUAL_TO_BUDGET_ID, "missing", 1) })
        assertEquals(MOVE_CATEGORY_MISSING, f.code { moveMoney(month, "missing", ACTUAL_TO_BUDGET_ID, 1) })
        f.edits.setBudgetAmount(groceries, month, -MAX_BUDGET_AMOUNT_MINOR)
        assertEquals(MOVE_UNDER_LIMIT, f.code { moveMoney(month, groceries, ACTUAL_TO_BUDGET_ID, 1) })
    }

    @Test
    fun anUndoSentAgainLeavesTheLineOfAnIdenticalEarlierMove() {
        val f = editsFixture()
        val groceries = f.id("categories", "Groceries")
        val dining = f.id("categories", "Dining")
        f.db.execute("DELETE FROM notes WHERE id = ?", "budget-$month")
        f.edits.setBudgetAmount(groceries, month, 500_000)
        f.edits.setBudgetAmount(dining, month, 0)
        f.edits.moveMoney(month, groceries, dining, 500, "$5.00")
        f.edits.moveMoney(month, groceries, dining, 500, "$5.00")
        val undo = MovedMoney(groceries, dining, 500, 499_500, 500, "$5.00")

        f.edits.undoMoveMoney(month, undo)
        f.edits.undoMoveMoney(month, undo)

        assertEquals("- Reassigned $5.00 from Groceries → Dining on November 21", f.note())
        assertEquals(499_500L, f.category(month, groceries).value("budgeted"))
    }
}
