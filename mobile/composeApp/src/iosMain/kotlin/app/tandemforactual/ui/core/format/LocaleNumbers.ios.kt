package app.tandemforactual.ui.core.format

import platform.Foundation.NSLocaleCurrencyCode
import platform.Foundation.NSNumber
import platform.Foundation.NSNumberFormatter
import platform.Foundation.NSNumberFormatterDecimalStyle
import platform.Foundation.NSNumberFormatterPercentStyle

private const val PERCENT_PER_RATIO = 100.0

internal actual fun platformFormatInteger(value: Long): String {
    val locale = appFormattingLocale()
    return withNumberFormatter("integer:$locale", {
        NSNumberFormatter().apply {
            this.locale = locale
            numberStyle = NSNumberFormatterDecimalStyle
            maximumFractionDigits = 0uL
        }
    }) { it.stringFromNumber(NSNumber(longLong = value)) ?: value.toString() }
}

internal actual fun platformFormatReportPercentage(ratio: Double): String {
    val locale = appFormattingLocale()
    return withNumberFormatter("percent:$locale", {
        NSNumberFormatter().apply {
            this.locale = locale
            numberStyle = NSNumberFormatterPercentStyle
            minimumFractionDigits = 0uL
            maximumFractionDigits = 1uL
        }
    }) { it.stringFromNumber(NSNumber(ratio.coerceAtLeast(0.0))) ?: "0%" }
}

internal actual fun platformFormatWholePercentage(value: Long): String {
    val locale = appFormattingLocale()
    return withNumberFormatter("whole-percent:$locale", {
        NSNumberFormatter().apply {
            this.locale = locale
            numberStyle = NSNumberFormatterPercentStyle
            minimumFractionDigits = 0uL
            maximumFractionDigits = 0uL
        }
    }) {
        it.stringFromNumber(NSNumber(value.toDouble() / PERCENT_PER_RATIO))
            ?: platformFormatReportPercentage(value.toDouble() / PERCENT_PER_RATIO)
    }
}

internal actual fun platformCurrencyCode(): String = appFormattingLocale().objectForKey(NSLocaleCurrencyCode) as String
