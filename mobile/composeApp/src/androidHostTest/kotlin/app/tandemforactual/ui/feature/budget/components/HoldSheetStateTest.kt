package app.tandemforactual.ui.feature.budget.components

import androidx.compose.runtime.mutableStateOf
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class HoldSheetStateTest {
    @Test
    fun openingSuggestsTheAmountAndShowsTheSheet() {
        val hold = HoldSheetState(mutableStateOf(false), mutableStateOf(false), mutableStateOf(0L))

        hold.open(12_000L)

        assertTrue(hold.showDialog && hold.mounted)
        assertEquals(12_000L, hold.amountMinor)
    }

    @Test
    fun theKeypadOpensOncePerOpeningSoAClosedOneStaysClosed() {
        val hold = HoldSheetState(mutableStateOf(false), mutableStateOf(false), mutableStateOf(0L))
        hold.open(12_000L)

        assertTrue(hold.opensKeypad())
        assertFalse(hold.opensKeypad())

        hold.open(12_000L)
        assertTrue(hold.opensKeypad())
    }
}
