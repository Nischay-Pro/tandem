package app.tandemforactual.ui

import app.tandemforactual.data.planning.Cadence
import app.tandemforactual.data.planning.PriceRise
import app.tandemforactual.data.planning.RecurringCharge
import app.tandemforactual.ui.core.format.asUiText
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.maskedCurrency
import app.tandemforactual.ui.feature.insights.priceRiseDetail
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.insights_subscriptions_price_rise
import app.tandemforactual.ui.generated.resources.insights_subscriptions_up_percent
import kotlin.test.Test
import kotlin.test.assertEquals

class SubscriptionPriceRiseTest {
    private fun charge(rise: PriceRise?) =
        RecurringCharge("netflix", Cadence.MONTHLY, 1_799, "2026-11-03", "2026-12-03", 4, rise, stopped = false)

    @Test
    fun describesHowMuchMoreASubscriptionCosts() {
        val state = AppState()
        val risen = charge(PriceRise(1_549, 1_799, "2026-11-03"))
        assertEquals(
            uiText(Res.string.insights_subscriptions_price_rise, state.maskedCurrency(1_549), 16L, state.maskedCurrency(3_000)),
            priceRiseDetail(state, risen),
        )
        state.privacyModeEnabled = true
        assertEquals(uiText(Res.string.insights_subscriptions_up_percent, 16L), priceRiseDetail(state, risen))
        assertEquals("".asUiText(), priceRiseDetail(state, charge(null)))
    }
}
