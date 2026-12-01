package app.tandemforactual.data.store

import app.tandemforactual.data.database.budgetFileName
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DemoBudgetTest {
    @Test
    fun theSampleBudgetIsNeverSharedOutsideTheApp() {
        assertTrue(isDemoBudgetId("${DEMO_BUDGET_PREFIX}envelope"))
        assertFalse(isDemoBudgetId("budget-1"))
        assertFalse(isDemoBudgetId(null))
        assertEquals("budget-1", sharedBudgetId(mapOf("selectedBudgetId" to "budget-1")))
        assertNull(sharedBudgetId(mapOf("selectedBudgetId" to "${DEMO_BUDGET_PREFIX}tracking")))
        assertNull(sharedBudgetId(mapOf("selectedBudgetId" to " ")))
        assertNull(sharedBudgetId(emptyMap()))
    }

    @Test
    fun theSampleBudgetCanBeStoredOnTheDevice() {
        assertEquals("${DEMO_BUDGET_PREFIX}envelope.sqlite", budgetFileName("${DEMO_BUDGET_PREFIX}envelope"))
        assertEquals("${DEMO_BUDGET_PREFIX}tracking.sqlite", budgetFileName("${DEMO_BUDGET_PREFIX}tracking"))
    }
}
