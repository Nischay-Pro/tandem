package app.tandemforactual.ui.core.format

import app.tandemforactual.ui.core.PERCENT
import app.tandemforactual.ui.core.USD_CURRENCY_CODE
import platform.Foundation.NSLocaleCurrencyCode
import platform.Foundation.NSNumber
import platform.Foundation.NSNumberFormatter
import platform.Foundation.NSNumberFormatterDecimalStyle
import platform.Foundation.NSNumberFormatterPercentStyle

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

internal actual fun platformFormatExactPercentage(ratio: Double): String {
    val locale = appFormattingLocale()
    return withNumberFormatter("exact-percent:$locale", {
        NSNumberFormatter().apply {
            this.locale = locale
            numberStyle = NSNumberFormatterPercentStyle
            minimumFractionDigits = 2uL
            maximumFractionDigits = 2uL
        }
    }) { it.stringFromNumber(NSNumber(ratio.coerceAtLeast(0.0))) ?: "0.00%" }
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
        it.stringFromNumber(NSNumber(value.toDouble() / PERCENT))
            ?: platformFormatReportPercentage(value.toDouble() / PERCENT)
    }
}

internal actual fun platformCurrencyCode(): String =
    appFormattingLocale().objectForKey(NSLocaleCurrencyCode) as? String ?: USD_CURRENCY_CODE
