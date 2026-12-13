package app.tandemforactual.ui.feature.accounts

import app.tandemforactual.data.planning.Holding
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.holding_sheet_cost_problem
import app.tandemforactual.ui.generated.resources.holding_sheet_currency_problem
import app.tandemforactual.ui.generated.resources.holding_sheet_name_problem
import app.tandemforactual.ui.generated.resources.holding_sheet_price_problem
import app.tandemforactual.ui.generated.resources.holding_sheet_units_problem
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class HoldingSheetTest {
    private val today = "2026-12-05"

    private fun draft(
        name: String = "vwrl",
        units: String = "12.5",
        cost: String = "1000",
        price: String = "",
        currency: String = "",
    ) = HoldingDraft(name, units, cost, price, currency)

    @Test
    fun unitsAcceptACommaAsTheDecimalMark() {
        assertEquals("12.5", parseUnits(" 12,5 "))
        assertEquals("1200.5", parseUnits("1,200.5"))
        assertEquals("1000", parseUnits("1,000"))
        assertEquals("1234567", parseUnits("1,234,567"))
        assertEquals("1200.5", parseUnits("1.200,5"))
        assertEquals("0.500", parseUnits("0,500"))
        assertNull(parseUnits("0"))
        assertNull(parseUnits("lots"))
    }

    @Test
    fun theFormGivesAHoldingPricedTodayWhenThePriceChanges() {
        val holding = holdingFrom(null, "brokerage", "EUR", draft(price = "90", currency = "usd"), null, today).getOrThrow()
        assertEquals(Holding(holding.id, "brokerage", "vwrl", "12.5", 100_000, 9_000, "USD", today), holding)
        val unpriced = holdingFrom(null, "brokerage", "EUR", draft(currency = "EUR"), null, today).getOrThrow()
        assertNull(unpriced.priceMinor)
        assertNull(unpriced.currency)
        assertNull(unpriced.pricedOn)
    }

    @Test
    fun anUnchangedPriceKeepsItsDateAndSource() {
        val fetched = Holding("h", "brokerage", "VWRL", "1", 0, 9_000, "USD", "2026-11-01", priceFetched = true)
        val kept = holdingFrom(fetched, "brokerage", "EUR", draft(units = "2", price = "90", currency = "USD"), null, today).getOrThrow()
        assertEquals(fetched.copy(name = "vwrl", units = "2", costBasisMinor = 100_000), kept)
        val changed = holdingFrom(fetched, "brokerage", "EUR", draft(price = "95", currency = "USD"), null, today).getOrThrow()
        assertEquals(today, changed.pricedOn)
        assertEquals(false, changed.priceFetched)
    }

    @Test
    fun theFormSaysWhatToFix() {
        fun problem(draft: HoldingDraft) = (holdingFrom(null, "a", "EUR", draft, null, today).exceptionOrNull() as? HoldingProblem)?.text
        assertEquals(Res.string.holding_sheet_name_problem, problem(draft(name = " ")))
        assertEquals(Res.string.holding_sheet_units_problem, problem(draft(units = "-1")))
        assertEquals(Res.string.holding_sheet_cost_problem, problem(draft(cost = "")))
        assertEquals(Res.string.holding_sheet_price_problem, problem(draft(price = "abc")))
        assertEquals(Res.string.holding_sheet_currency_problem, problem(draft(currency = "US")))
    }
}
