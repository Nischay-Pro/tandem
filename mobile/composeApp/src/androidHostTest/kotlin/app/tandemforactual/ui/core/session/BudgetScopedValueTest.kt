package app.tandemforactual.ui.core.session

import app.tandemforactual.ui.core.session.banking.BudgetScopedValue
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class BudgetScopedValueTest {
    @Test
    fun onlyExposesValuesForTheirBudget() {
        val scoped = BudgetScopedValue("budget-a", listOf("linked account"))

        assertEquals(listOf("linked account"), scoped.forBudget("budget-a"))
        assertNull(scoped.forBudget("budget-b"))
    }
}
