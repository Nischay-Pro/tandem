package app.tandemforactual.ui.core.format

import app.tandemforactual.ui.core.STORED_AMOUNT_DIGITS
import java.math.BigDecimal
import java.text.DecimalFormatSymbols
import java.text.NumberFormat
import java.util.Currency
import java.util.Locale

internal actual fun platformFormatDeviceCurrency(
    minorUnits: Long,
    fractionDigits: Int?,
): String {
    val locale = Locale.getDefault()
    val currency = deviceCurrency(locale)
    val digits = fractionDigits ?: currency.fractionDigits()
    return cachedFormat(FormatKey("currency", locale, detail = currency?.currencyCode, digits = digits)) {
        NumberFormat.getCurrencyInstance(locale).apply {
            if (currency != null) this.currency = currency
            minimumFractionDigits = digits
            maximumFractionDigits = digits
        }
    }.format(BigDecimal.valueOf(roundForDisplay(minorUnits, digits)).movePointLeft(STORED_AMOUNT_DIGITS))
}

internal actual fun platformFormatDeviceDecimal(
    minorUnits: Long,
    fractionDigits: Int,
): String {
    val locale = Locale.getDefault()
    return cachedFormat(FormatKey("decimal", locale, digits = fractionDigits)) {
        NumberFormat.getNumberInstance(locale).apply {
            minimumFractionDigits = fractionDigits
            maximumFractionDigits = fractionDigits
        }
    }.format(BigDecimal.valueOf(minorUnits).movePointLeft(STORED_AMOUNT_DIGITS))
}

internal actual fun platformDeviceSeparators(): DecimalSeparators {
    val symbols = DecimalFormatSymbols.getInstance(Locale.getDefault())
    return DecimalSeparators(decimal = symbols.decimalSeparator, grouping = symbols.groupingSeparator)
}

internal actual fun platformDeviceCurrencyDigits(): Int = deviceCurrency(Locale.getDefault()).fractionDigits()

private fun deviceCurrency(locale: Locale): Currency? =
    try {
        Currency.getInstance(locale)
    } catch (_: IllegalArgumentException) {
        null
    }

private fun Currency?.fractionDigits(): Int = this?.defaultFractionDigits?.takeIf { it >= 0 } ?: STORED_AMOUNT_DIGITS
