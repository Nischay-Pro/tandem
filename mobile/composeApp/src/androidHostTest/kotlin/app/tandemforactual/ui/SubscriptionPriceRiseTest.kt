package app.tandemforactual.ui

import app.tandemforactual.data.planning.Cadence
import app.tandemforactual.data.planning.PriceRise
import app.tandemforactual.data.planning.RecurringCharge
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.feature.insights.priceRiseDetail
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SubscriptionPriceRiseTest {
    private fun charge(rise: PriceRise?) =
        RecurringCharge("netflix", Cadence.MONTHLY, 1_799, "2026-11-03", "2026-12-03", 4, rise, stopped = false)

    @Test
    fun describesHowMuchMoreASubscriptionCosts() {
        val state = AppState()
        val risen = charge(PriceRise(1_549, 1_799, "2026-11-03"))
        val detail = priceRiseDetail(state, risen)
        assertTrue(detail.startsWith("Up from "), detail)
        assertTrue(detail.contains("15.49"), detail)
        assertTrue(detail.contains("+16%"), detail)
        assertTrue(detail.contains("30.00"), detail)
        assertTrue(detail.endsWith(" a year"), detail)
        state.privacyModeEnabled = true
        assertEquals("Up 16%", priceRiseDetail(state, risen))
        assertEquals("", priceRiseDetail(state, charge(null)))
    }
}
