package app.tandemforactual.data.counting

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CountingOptionsTest {
    @Test
    fun theDefaultsAreActuals() {
        val defaults = CountingOptions()
        assertTrue(AccountClass.entries.all(defaults::inNetWorth))
        assertTrue(defaults.offBudgetTransfersAsSpending)
        assertTrue(defaults.hiddenCategoriesInSpending)
        assertEquals(CountingOptions(true, true, true, true, true, true), defaults)
    }

    @Test
    fun everyClassCanBeLeftOutButEverydayAccounts() {
        val none = CountingOptions(false, false, false, false, false, false)
        assertEquals(listOf(AccountClass.EVERYDAY), AccountClass.entries.filter(none::inNetWorth))
        assertFalse(none.offBudgetTransfersAsSpending)
        assertFalse(none.hiddenCategoriesInSpending)
    }
}
