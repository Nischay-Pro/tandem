package app.tandemforactual.ui.core.format

import java.text.NumberFormat
import java.util.Currency
import java.util.Locale

private const val PERCENT_PER_RATIO = 100.0

internal actual fun platformFormatInteger(value: Long): String {
    val locale = Locale.getDefault()
    return cachedFormat(FormatKey("integer", locale)) { NumberFormat.getIntegerInstance(locale) }.format(value)
}

internal actual fun platformFormatReportPercentage(ratio: Double): String = percentFormat(1).format(ratio.coerceAtLeast(0.0))

internal actual fun platformFormatWholePercentage(value: Long): String = percentFormat(0).format(value.toDouble() / PERCENT_PER_RATIO)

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
    runCatching { Currency.getInstance(Locale.getDefault()).currencyCode }.getOrDefault("XXX")
