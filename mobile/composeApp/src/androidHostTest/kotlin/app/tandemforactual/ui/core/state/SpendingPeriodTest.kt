package app.tandemforactual.ui.core.state

import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-rUS")
class SpendingPeriodTest {
    @Test
    fun theCurrentBudgetMonthShowsThePeriodHoldingToday() {
        val state = AppState()
        state.monthStartDay = 25
        state.selectedMonthId = "2026-12"
        assertEquals("2026-11", state.selectedSpendingPeriod("2026-12-10"))
        assertEquals("November 2026", state.selectedSpendingPeriodLabel("2026-12-10"))
        assertEquals("2026-12", state.selectedSpendingPeriod("2026-12-25"))
        assertEquals("December 2026", state.selectedSpendingPeriodLabel("2026-12-25"))
        state.selectedMonthId = "2026-10"
        assertEquals("2026-10", state.selectedSpendingPeriod("2026-12-10"))
        state.monthStartDay = 1
        state.selectedMonthId = "2026-12"
        assertEquals("2026-12", state.selectedSpendingPeriod("2026-12-10"))
    }
}
