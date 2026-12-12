package app.tandemforactual.ui

import app.tandemforactual.data.planning.CurrencyInfo
import app.tandemforactual.data.planning.currencyInfo
import app.tandemforactual.data.regions.Region
import app.tandemforactual.ui.core.format.flagCode
import app.tandemforactual.ui.core.format.flagEmoji
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class FlagCodesTest {
    @Test
    fun countriesUseTheirOwnFlagAndTheUnitedKingdomUsesGb() {
        assertEquals("DE", Region.DE.flagCode)
        assertEquals("US", Region.US.flagCode)
        assertEquals("GB", Region.UK.flagCode)
        assertEquals("EU", Region.EU.flagCode)
        assertNull(Region.GLOBAL.flagCode)
    }

    @Test
    fun theEuropeanUnionHasARealFlag() {
        assertEquals("🇪🇺", flagEmoji("EU"))
        assertEquals("", flagEmoji(""))
    }

    @Test
    fun currenciesUseTheIssuersFlag() {
        assertEquals("EU", currencyInfo("EUR").flagCode)
        assertEquals("US", currencyInfo("USD").flagCode)
        assertEquals("GB", currencyInfo("GBP").flagCode)
        assertEquals("DK", currencyInfo("DKK").flagCode)
        assertEquals("FR", CurrencyInfo("ZZZ", "", "Test", "FR").flagCode)
    }

    @Test
    fun currencyUnionsWithoutAFlagAndUnknownCodesHaveNone() {
        assertNull(currencyInfo("XOF").flagCode)
        assertNull(currencyInfo("XCD").flagCode)
        assertNull(currencyInfo("QQQ").flagCode)
    }
}
