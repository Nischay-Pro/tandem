package app.tandemforactual.ui.core.format

/** The currency's name in the device language, or null when the device doesn't know it. */
internal expect fun platformCurrencyName(code: String): String?

/** The country's or territory's name in the device language, or null when the device doesn't know it. */
internal expect fun platformCountryName(code: String): String?

/** The flag emoji of a two-letter country code, or empty for anything else. */
internal fun flagEmoji(country: String): String {
    if (country.length != 2 || country.any { it !in 'A'..'Z' }) return ""
    return country.map { "\uD83C${(0xDDE6 + (it - 'A')).toChar()}" }.joinToString("")
}
