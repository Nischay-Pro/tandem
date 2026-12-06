package app.tandemforactual.ui.core.state

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class StartingBalancesTest {
    @Test
    fun matchesTheNamesActualWritesIgnoringCaseLikeActual() {
        assertTrue(isStartingBalancesCategory("Starting Balances"))
        assertTrue(isStartingBalancesCategory("starting balances"))
        assertFalse(isStartingBalancesCategory("Starting Balance"))
        assertFalse(isStartingBalancesCategory(null))
        assertTrue(isStartingBalancePayee("STARTING BALANCE"))
        assertFalse(isStartingBalancePayee("Starting Balances"))
        assertFalse(isStartingBalancePayee(null))
    }
}
