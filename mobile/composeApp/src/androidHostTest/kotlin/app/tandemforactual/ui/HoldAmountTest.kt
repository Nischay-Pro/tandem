package app.tandemforactual.ui

import app.tandemforactual.ui.feature.budget.holdableAmount
import app.tandemforactual.ui.feature.budget.suggestedHoldAmount
import kotlin.test.Test
import kotlin.test.assertEquals

class HoldAmountTest {
    @Test
    fun theSheetSuggestsHoldingEverythingReadyToAssign() {
        assertEquals(50_000L, suggestedHoldAmount(readyToAssignMinor = 50_000))
        assertEquals(0L, suggestedHoldAmount(readyToAssignMinor = 0))
        assertEquals(0L, suggestedHoldAmount(readyToAssignMinor = -1))
    }

    @Test
    fun aHoldAddsUpToWhatIsReadyToAssign() {
        assertEquals(20_000L, holdableAmount(20_000, readyToAssignMinor = 20_000))
        assertEquals(1L, holdableAmount(1, readyToAssignMinor = 20_000))
        assertEquals(20_000L, holdableAmount(20_001, readyToAssignMinor = 20_000))
        assertEquals(0L, holdableAmount(1, readyToAssignMinor = 0))
        assertEquals(0L, holdableAmount(1, readyToAssignMinor = -20_000))
        assertEquals(0L, holdableAmount(0, readyToAssignMinor = 5_000))
    }
}
