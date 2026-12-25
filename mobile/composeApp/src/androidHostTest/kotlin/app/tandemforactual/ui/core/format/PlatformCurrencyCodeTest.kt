package app.tandemforactual.ui.core.format

import java.util.Locale
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

class PlatformCurrencyCodeTest {
    private val original = Locale.getDefault()

    @AfterTest
    fun restore() = Locale.setDefault(original)

    @Test
    fun aDeviceLanguageWithoutACountryGivesARealCurrencyNotTheUnknownCode() {
        Locale.setDefault(Locale.forLanguageTag("en"))

        assertEquals("USD", platformCurrencyCode())
    }

    @Test
    fun aDeviceRegionGivesItsOwnCurrency() {
        Locale.setDefault(Locale.forLanguageTag("de-DE"))

        assertEquals("EUR", platformCurrencyCode())
    }
}
