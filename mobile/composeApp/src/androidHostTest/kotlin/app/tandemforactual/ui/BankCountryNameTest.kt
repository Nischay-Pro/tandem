package app.tandemforactual.ui

import app.tandemforactual.ui.core.format.asUiText
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.feature.banking.countryName
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.bank_country_gb
import kotlin.test.Test
import kotlin.test.assertEquals

class BankCountryNameTest {
    @Test
    fun knownCountriesAreTranslatedAndOthersKeepTheirCode() {
        assertEquals(uiText(Res.string.bank_country_gb), countryName("GB"))
        assertEquals("ZZ".asUiText(), countryName("ZZ"))
    }
}
