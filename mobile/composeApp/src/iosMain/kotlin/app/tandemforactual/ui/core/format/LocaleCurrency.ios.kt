package app.tandemforactual.ui.core.format

import app.tandemforactual.ui.core.STORED_AMOUNT_DIGITS
import kotlin.math.pow
import platform.Foundation.NSNumber
import platform.Foundation.NSNumberFormatter
import platform.Foundation.NSNumberFormatterCurrencyStyle
import platform.Foundation.NSNumberFormatterDecimalStyle

internal actual fun platformFormatDeviceCurrency(
    minorUnits: Long,
    fractionDigits: Int?,
): String {
    val locale = appFormattingLocale()
    val digits = fractionDigits ?: platformDeviceCurrencyDigits()
    return withNumberFormatter("currency:$locale:$digits", {
        NSNumberFormatter().apply {
            this.locale = locale
            numberStyle = NSNumberFormatterCurrencyStyle
            minimumFractionDigits = digits.toULong()
            maximumFractionDigits = digits.toULong()
        }
    }) { formatter -> formatter.stringFromNumber(NSNumber(roundForDisplay(minorUnits, digits).inUnits())) ?: "" }
}

internal actual fun platformFormatDeviceDecimal(
    minorUnits: Long,
    fractionDigits: Int,
): String = withDecimalFormatter(fractionDigits) { it.stringFromNumber(NSNumber(minorUnits.inUnits())) ?: "" }

internal actual fun platformDeviceSeparators(): DecimalSeparators =
    withDecimalFormatter(STORED_AMOUNT_DIGITS) { formatter ->
        DecimalSeparators(
            decimal = formatter.decimalSeparator.firstOrNull() ?: '.',
            grouping = formatter.groupingSeparator.firstOrNull() ?: ',',
        )
    }

internal actual fun platformDeviceCurrencyDigits(): Int {
    val locale = appFormattingLocale()
    return withNumberFormatter("currency:$locale", {
        NSNumberFormatter().apply {
            this.locale = locale
            numberStyle = NSNumberFormatterCurrencyStyle
        }
    }) { it.maximumFractionDigits.toInt() }
}

private fun <T> withDecimalFormatter(
    fractionDigits: Int,
    use: (NSNumberFormatter) -> T,
): T {
    val locale = appFormattingLocale()
    return withNumberFormatter("decimal:$locale:$fractionDigits", {
        NSNumberFormatter().apply {
            this.locale = locale
            numberStyle = NSNumberFormatterDecimalStyle
            usesGroupingSeparator = true
            minimumFractionDigits = fractionDigits.toULong()
            maximumFractionDigits = fractionDigits.toULong()
        }
    }, use)
}

private fun Long.inUnits(): Double = toDouble() / 10.0.pow(STORED_AMOUNT_DIGITS)
