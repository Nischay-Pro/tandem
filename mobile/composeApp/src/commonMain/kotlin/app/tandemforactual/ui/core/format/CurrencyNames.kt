package app.tandemforactual.ui.core.format

import app.tandemforactual.data.planning.CurrencyInfo
import app.tandemforactual.ui.core.EURO_CURRENCY_CODE
import app.tandemforactual.ui.core.EU_FLAG_REGION

/** The currency's name in the device language, or null when the device doesn't know it. */
internal expect fun platformCurrencyName(code: String): String?

/** The country's or territory's name in the device language, or null when the device doesn't know it. */
internal expect fun platformCountryName(code: String): String?

/** The flag emoji of a two-letter country code, or empty for anything else. */
internal fun flagEmoji(country: String): String {
    if (country.length != 2 || country.any { it !in 'A'..'Z' }) return ""
    return country.map { "\uD83C${(REGIONAL_INDICATOR_A_LOW_SURROGATE + (it - 'A')).toChar()}" }.joinToString("")
}

/** The flag that stands for the currency: the EU's for the euro, else the issuing country's, or null for a union without one. */
internal val CurrencyInfo.flagCode: String?
    get() {
        val issuer = code.take(2)
        return when {
            code == EURO_CURRENCY_CODE -> EU_FLAG_REGION
            issuer in countryCodes -> issuer
            else -> countryCodes.singleOrNull()
        }
    }

private const val REGIONAL_INDICATOR_A_LOW_SURROGATE = 0xDDE6
