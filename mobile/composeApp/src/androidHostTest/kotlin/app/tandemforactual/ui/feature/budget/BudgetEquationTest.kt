package app.tandemforactual.ui.feature.budget

import app.tandemforactual.ui.core.state.LiveBudgetMonthSummary
import app.tandemforactual.ui.feature.budget.grid.GridValue
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.budget_equation_available
import app.tandemforactual.ui.generated.resources.budget_equation_budgeted
import app.tandemforactual.ui.generated.resources.budget_equation_held
import app.tandemforactual.ui.generated.resources.budget_equation_income
import app.tandemforactual.ui.generated.resources.budget_equation_overspent_last_month
import app.tandemforactual.ui.generated.resources.budget_equation_refunds
import app.tandemforactual.ui.generated.resources.budget_equation_saved
import app.tandemforactual.ui.generated.resources.budget_equation_spent
import app.tandemforactual.ui.generated.resources.budget_to_budget
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class BudgetEquationTest {
    private fun month(
        toBudget: Long? = 12_709,
        available: Long? = 500_000,
        budgeted: Long? = null,
        overspent: Long? = -2_500,
        held: Long? = 10_000,
        income: Long? = 600_000,
        spent: Long? = -420_000,
    ) = LiveBudgetMonthSummary(
        toBudgetMinor = toBudget,
        incomeAvailableMinor = available,
        totalBudgetedMinor = budgeted,
        totalSpentMinor = spent,
        groups = emptyList(),
        heldForNextMonthMinor = held,
        totalIncomeMinor = income,
        lastMonthOverspentMinor = overspent,
    )

    @Test
    fun anEnvelopeMonthAddsUpToWhatIsLeftToBudget() {
        val equation = budgetEquation(month(), tracking = false)!!
        assertEquals(
            listOf(
                EquationTerm(Res.string.budget_equation_available, 500_000),
                EquationTerm(Res.string.budget_equation_overspent_last_month, 2_500, subtract = true),
                EquationTerm(Res.string.budget_equation_budgeted, 474_791, subtract = true),
                EquationTerm(Res.string.budget_equation_held, 10_000, subtract = true),
            ),
            equation.terms,
        )
        assertEquals(EquationTerm(Res.string.budget_to_budget, 12_709), equation.result)
        val total = equation.terms.sumOf { if (it.subtract) -it.minor else it.minor }
        assertEquals(equation.result.minor, total)
    }

    @Test
    fun nothingOverspentOrHeldLeavesThoseTermsOut() {
        val equation = budgetEquation(month(overspent = null, held = null), tracking = false)!!
        assertEquals(listOf(Res.string.budget_equation_available, Res.string.budget_equation_budgeted), equation.terms.map { it.label })
        assertNull(budgetEquation(month(available = null), tracking = false))
        assertNull(budgetEquation(month(toBudget = null), tracking = false))
    }

    @Test
    fun automaticIncomeRolloverIsHeldInsteadOfCountedAsBudgeted() {
        val equation =
            budgetEquation(
                month(toBudget = 200_000, available = 390_000, budgeted = -150_000, overspent = 0, held = 0),
                tracking = false,
            )!!

        assertEquals(
            listOf(
                EquationTerm(Res.string.budget_equation_available, 390_000),
                EquationTerm(Res.string.budget_equation_budgeted, 150_000, subtract = true),
                EquationTerm(Res.string.budget_equation_held, 40_000, subtract = true),
            ),
            equation.terms,
        )
        assertEquals(EquationTerm(Res.string.budget_to_budget, 200_000), equation.result)
    }

    @Test
    fun aNegativeNetBudgetedAddsBackInsteadOfShowingAsHeld() {
        val equation =
            budgetEquation(
                month(toBudget = 420_000, available = 400_000, budgeted = 20_000, overspent = 0, held = 0),
                tracking = false,
            )!!

        assertEquals(
            listOf(
                EquationTerm(Res.string.budget_equation_available, 400_000),
                EquationTerm(Res.string.budget_equation_budgeted, 20_000),
            ),
            equation.terms,
        )
    }

    @Test
    fun negativeHeldMoneyAddsBackInsteadOfShowingTwoMinuses() {
        val equation =
            budgetEquation(
                month(toBudget = 330_000, available = 400_000, budgeted = -100_000, overspent = 0, held = 0),
                tracking = false,
            )!!

        assertEquals(
            listOf(
                EquationTerm(Res.string.budget_equation_available, 400_000),
                EquationTerm(Res.string.budget_equation_budgeted, 100_000, subtract = true),
                EquationTerm(Res.string.budget_equation_held, 30_000),
            ),
            equation.terms,
        )
    }

    @Test
    fun nothingBudgetedKeepsActualsMinus() {
        val equation =
            budgetEquation(
                month(toBudget = 400_000, available = 400_000, budgeted = 0, overspent = 0, held = 0),
                tracking = false,
            )!!

        assertEquals(EquationTerm(Res.string.budget_equation_budgeted, 0, subtract = true), equation.terms.last())
    }

    @Test
    fun aTrackingMonthSubtractsSpendingFromIncome() {
        val equation = budgetEquation(month(), tracking = true)!!
        assertEquals(
            listOf(
                EquationTerm(Res.string.budget_equation_income, 600_000),
                EquationTerm(Res.string.budget_equation_spent, 420_000, subtract = true),
            ),
            equation.terms,
        )
        assertEquals(EquationTerm(Res.string.budget_equation_saved, 180_000), equation.result)
        assertNull(budgetEquation(month(income = null), tracking = true))
        assertNull(budgetEquation(month(spent = null), tracking = true))
    }

    @Test
    fun aTrackingMonthAddsNetRefundsToIncome() {
        val equation = budgetEquation(month(income = 600_000, spent = 50_000), tracking = true)!!

        assertEquals(
            listOf(EquationTerm(Res.string.budget_equation_income, 600_000), EquationTerm(Res.string.budget_equation_refunds, 50_000)),
            equation.terms,
        )
        assertEquals(EquationTerm(Res.string.budget_equation_saved, 650_000), equation.result)
    }

    @Test
    fun theGridShowsAllThreeFiguresOrJustTheOneChosen() {
        assertEquals(listOf(GridValue.BUDGETED, GridValue.SPENT, GridValue.BALANCE), GridValue.ALL.columns)
        assertEquals(listOf(GridValue.BALANCE), GridValue.BALANCE.columns)
    }
}
