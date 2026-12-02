package app.tandemforactual.ui

import app.tandemforactual.ui.core.state.LiveBudgetMonthSummary
import app.tandemforactual.ui.feature.home.categoryBalanceLine
import app.tandemforactual.ui.feature.home.monthSummaryRows
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.home_category_left
import app.tandemforactual.ui.generated.resources.home_category_over_by
import app.tandemforactual.ui.generated.resources.home_month_budgeted
import app.tandemforactual.ui.generated.resources.home_month_income
import app.tandemforactual.ui.generated.resources.home_month_spent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class HomeMonthSummaryRowsTest {
    private fun month(
        spent: Long,
        income: Long? = 300_000,
    ) = LiveBudgetMonthSummary(
        toBudgetMinor = 50_000,
        incomeAvailableMinor = 450_000,
        totalBudgetedMinor = -200_000,
        totalSpentMinor = spent,
        groups = emptyList(),
        totalIncomeMinor = income,
    )

    @Test
    fun incomeIsThisMonthsIncomeWithoutCarriedOverMoney() {
        assertEquals(
            listOf(
                Res.string.home_month_income to 300_000L,
                Res.string.home_month_budgeted to 200_000L,
                Res.string.home_month_spent to 120_000L,
            ),
            monthSummaryRows(month(spent = -120_000)),
        )
    }

    @Test
    fun refundsBeyondSpendingShowNothingSpent() {
        assertEquals(Res.string.home_month_spent to 0L, monthSummaryRows(month(spent = 4_000)).last())
    }

    @Test
    fun rowsWithoutAnAmountAreLeftOut() {
        assertEquals(
            listOf(Res.string.home_month_budgeted, Res.string.home_month_spent),
            monthSummaryRows(month(spent = 0, income = null)).map { it.first },
        )
        assertEquals(emptyList(), monthSummaryRows(null))
    }

    @Test
    fun categoryBalancesStayHiddenWhenAmountsAreHidden() {
        assertEquals(Res.string.home_category_left to 3_000L, categoryBalanceLine(3_000, hidden = false))
        assertEquals(Res.string.home_category_over_by to 2_000L, categoryBalanceLine(-2_000, hidden = false))
        assertNull(categoryBalanceLine(-2_000, hidden = true))
        assertNull(categoryBalanceLine(3_000, hidden = true))
    }
}
