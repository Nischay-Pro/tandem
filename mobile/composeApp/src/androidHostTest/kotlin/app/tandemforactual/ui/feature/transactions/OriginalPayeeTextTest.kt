package app.tandemforactual.ui.feature.transactions

import app.tandemforactual.ui.core.state.AppState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class OriginalPayeeTextTest {
    @Test
    fun theOriginalTextShowsOnlyWhenItDiffersFromThePayee() {
        assertEquals("SQ *BLUE BOTTLE 1234", originalPayeeText(" SQ *BLUE BOTTLE 1234 ", "Blue Bottle"))
        assertNull(originalPayeeText("blue bottle", "Blue Bottle "))
        assertNull(originalPayeeText(" ", "Blue Bottle"))
        assertNull(originalPayeeText(null, "Blue Bottle"))
    }

    @Test
    fun usingTheOriginalTextUpdatesTheFormAndItsSavedBaseline() {
        val state =
            AppState().apply {
                transactionPayee = "Blue Bottle"
                newTransactionPayeeId = "payee-old"
                selectedTransactionPayeeName = "Blue Bottle"
                selectedTransactionPayeeId = "payee-old"
            }

        state.adoptSavedPayee("payee-new", "SQ *BLUE BOTTLE 1234")

        assertEquals("SQ *BLUE BOTTLE 1234", state.transactionPayee)
        assertEquals("payee-new", state.newTransactionPayeeId)
        assertEquals("SQ *BLUE BOTTLE 1234", state.selectedTransactionPayeeName)
        assertEquals("payee-new", state.selectedTransactionPayeeId)
    }
}
