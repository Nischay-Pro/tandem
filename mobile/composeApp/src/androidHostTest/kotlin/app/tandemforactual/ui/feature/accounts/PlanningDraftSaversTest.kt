package app.tandemforactual.ui.feature.accounts

import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.SaverScope
import app.tandemforactual.data.planning.Compounding
import app.tandemforactual.ui.core.state.forBudget
import app.tandemforactual.ui.core.state.ofState
import app.tandemforactual.ui.feature.accounts.crypto.CryptoDraft
import app.tandemforactual.ui.feature.accounts.crypto.CryptoDraftSaver
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PlanningDraftSaversTest {
    private val scope = SaverScope { true }
    private val holding = HoldingDraft("Index fund", "12.5", "1,200.00", "104.20", "USD")
    private val deposit = DepositDraft("4.25", Compounding.MONTHLY, "150.00", "2027-06-30")
    private val crypto = CryptoDraft("bitcoin", "BTC", "Bitcoin", "0.25", "", "savings")

    private fun <T : Any> Saver<T, Any>.save(value: T) = with(this) { scope.save(value) }

    @Test
    fun aHoldingDraftComesBackForItsBudget() {
        val saver = HoldingDraftSaver.ofState().forBudget("household-budget")
        val saved = saver.save(mutableStateOf(holding))
        assertEquals(holding, saver.restore(saved!!)?.value)
    }

    @Test
    fun aHoldingDraftSavedUnderAnotherBudgetIsDropped() {
        val saved = HoldingDraftSaver.ofState().forBudget("household-budget").save(mutableStateOf(holding))
        assertNull(HoldingDraftSaver.ofState().forBudget("holiday-budget").restore(saved!!))
    }

    @Test
    fun aMalformedHoldingDraftIsDroppedInsteadOfThrowing() {
        val saver = HoldingDraftSaver.ofState().forBudget("household-budget")
        assertNull(saver.restore(listOf("household-budget", listOf("Index fund", 12))))
        assertNull(saver.restore("garbage"))
    }

    @Test
    fun aDepositDraftComesBackAndAnUnknownCompoundingIsDropped() {
        val saver = DepositDraftSaver.ofState().forBudget("household-budget")
        val saved = saver.save(mutableStateOf(deposit))
        assertEquals(deposit, saver.restore(saved!!)?.value)
        assertNull(saver.restore(listOf("household-budget", listOf("4.25", "HOURLY", "", ""))))
    }

    @Test
    fun aCryptoDraftComesBackForItsBudgetOnly() {
        val saved = CryptoDraftSaver.forBudget("household-budget").save(crypto)
        assertEquals(crypto, CryptoDraftSaver.forBudget("household-budget").restore(saved!!))
        assertNull(CryptoDraftSaver.forBudget("holiday-budget").restore(saved))
        assertNull(CryptoDraftSaver.forBudget("household-budget").restore(listOf("household-budget", listOf("bitcoin"))))
    }
}
