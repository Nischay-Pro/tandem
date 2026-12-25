package app.tandemforactual.ui.core.format

import app.tandemforactual.ui.core.PERCENT
import app.tandemforactual.ui.core.USD_CURRENCY_CODE
import java.text.NumberFormat
import java.util.Currency
import java.util.Locale

internal actual fun platformFormatInteger(value: Long): String {
    val locale = Locale.getDefault()
    return cachedFormat(FormatKey("integer", locale)) { NumberFormat.getIntegerInstance(locale) }.format(value)
}

internal actual fun platformFormatReportPercentage(ratio: Double): String = percentFormat(1).format(ratio.coerceAtLeast(0.0))

internal actual fun platformFormatWholePercentage(value: Long): String = percentFormat(0).format(value.toDouble() / PERCENT)

internal actual fun platformFormatExactPercentage(ratio: Double): String {
    val locale = Locale.getDefault()
    return cachedFormat(FormatKey("exact-percent", locale)) {
        NumberFormat.getPercentInstance(locale).apply {
            minimumFractionDigits = EXACT_PERCENT_DIGITS
            maximumFractionDigits = EXACT_PERCENT_DIGITS
        }
    }.format(ratio.coerceAtLeast(0.0))
}

private const val EXACT_PERCENT_DIGITS = 2

private fun percentFormat(maximumFractionDigits: Int): NumberFormat {
    val locale = Locale.getDefault()
    return cachedFormat(FormatKey("percent", locale, digits = maximumFractionDigits)) {
        NumberFormat.getPercentInstance(locale).apply {
            minimumFractionDigits = 0
            this.maximumFractionDigits = maximumFractionDigits
        }
    }
}

internal actual fun platformCurrencyCode(): String =
    try {
        Currency.getInstance(Locale.getDefault())?.currencyCode ?: USD_CURRENCY_CODE
    } catch (expected: IllegalArgumentException) {
        USD_CURRENCY_CODE
    }
