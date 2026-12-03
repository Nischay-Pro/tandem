package app.tandemforactual.ui.feature.budget.components

import androidx.compose.runtime.mutableStateOf
import app.tandemforactual.ui.core.state.AppState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull

class HoldSheetStateTest {
    @Test
    fun clearingStartsTheHoldAgainFromZero() {
        val hold =
            HoldSheetState(
                mutableStateOf(true),
                mutableStateOf(true),
                mutableStateOf(0L),
                mutableStateOf(true),
                mutableStateOf(null),
                mutableStateOf(null),
                mutableStateOf(false),
                mutableStateOf(null),
            )
        val state = AppState()
        hold.enterDigit(state, 5)
        hold.chooseOperator(state, "+")

        hold.clear()

        assertEquals(0L, hold.amountMinor)
        assertNull(hold.accumulator)
        assertNull(hold.operator)
        assertFalse(hold.enterNewOperand)
    }
}
