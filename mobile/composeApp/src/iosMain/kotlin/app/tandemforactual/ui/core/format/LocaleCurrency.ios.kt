package app.tandemforactual.ui.core.format

import app.tandemforactual.data.store.BudgetDisplaySettings
import app.tandemforactual.ui.core.AFTER_AMOUNT_SYMBOL_POSITION
import app.tandemforactual.ui.core.APOSTROPHE_DOT_NUMBER_FORMAT
import app.tandemforactual.ui.core.COMMA_DOT_IN_NUMBER_FORMAT
import app.tandemforactual.ui.core.COMMA_DOT_NUMBER_FORMAT
import app.tandemforactual.ui.core.DOT_COMMA_NUMBER_FORMAT
import app.tandemforactual.ui.core.HUNDREDTHS_PER_UNIT
import app.tandemforactual.ui.core.NARROW_NO_BREAK_SPACE
import app.tandemforactual.ui.core.SPACE_COMMA_NUMBER_FORMAT
import app.tandemforactual.ui.core.STORED_AMOUNT_DIGITS
import kotlin.math.abs
import kotlin.math.pow
import platform.Foundation.NSLocale
import platform.Foundation.NSNumber
import platform.Foundation.NSNumberFormatter
import platform.Foundation.NSNumberFormatterCurrencyStyle
import platform.Foundation.NSNumberFormatterDecimalStyle

internal actual fun platformFormatCurrency(
    minorUnits: Long,
    displaySettings: BudgetDisplaySettings?,
): String {
    if (displaySettings == null) {
        val locale = appFormattingLocale()
        return withNumberFormatter("currency:$locale", {
            NSNumberFormatter().apply {
                this.locale = locale
                numberStyle = NSNumberFormatterCurrencyStyle
            }
        }) { formatter ->
            val shown = roundForDisplay(minorUnits, formatter.maximumFractionDigits.toInt())
            formatter.stringFromNumber(NSNumber(shown.toDouble() / HUNDREDTHS_PER_UNIT)) ?: ""
        }
    }
    val fractionDigits = displaySettings.currencyFractionDigits()
    val shown = roundForDisplay(minorUnits, if (displaySettings.hideFraction) 0 else fractionDigits)
    val amount = formatBudgetNumber(abs(shown.toDouble()), displaySettings, fractionDigits)
    val symbol = displaySettings.currencySymbol
    val separator = if (displaySettings.currencySpaceBetweenAmountAndSymbol) NARROW_NO_BREAK_SPACE else ""
    val formatted =
        if (displaySettings.currencySymbolPosition == AFTER_AMOUNT_SYMBOL_POSITION) {
            "$amount$separator$symbol"
        } else {
            "$symbol$separator$amount"
        }
    return if (shown < 0) "-$formatted" else formatted
}

internal actual fun platformFormatReportCurrency(
    minorUnits: Long,
    currencyCode: String?,
    fractionDigits: Int?,
): String {
    val locale = appFormattingLocale()
    val defaultDigits =
        withNumberFormatter("currency:$locale:$currencyCode", {
            NSNumberFormatter().apply {
                this.locale = locale
                numberStyle = NSNumberFormatterCurrencyStyle
                if (currencyCode != null) this.currencyCode = currencyCode
            }
        }) { it.maximumFractionDigits.toInt() }
    val digits = fractionDigits?.coerceIn(0, 6) ?: defaultDigits
    return withNumberFormatter("currency:$locale:$currencyCode:$digits", {
        NSNumberFormatter().apply {
            this.locale = locale
            numberStyle = NSNumberFormatterCurrencyStyle
            if (currencyCode != null) this.currencyCode = currencyCode
            minimumFractionDigits = digits.toULong()
            maximumFractionDigits = digits.toULong()
        }
    }) { formatter ->
        val shown = roundForDisplay(minorUnits, digits)
        formatter.stringFromNumber(NSNumber(shown.toDouble() / 10.0.pow(STORED_AMOUNT_DIGITS.toDouble()))) ?: ""
    }
}

internal actual fun platformFormatDecimal(
    minorUnits: Long,
    displaySettings: BudgetDisplaySettings?,
): String =
    formatBudgetNumber(minorUnits, displaySettings, typedAmountDigits(displaySettings.currencyFractionDigits()), hideFraction = false)

internal actual fun platformParseDecimalMinorUnits(
    value: String,
    displaySettings: BudgetDisplaySettings?,
): Long? {
    val locale = numberLocale(displaySettings)
    val fractionDigits = typedAmountDigits(displaySettings.currencyFractionDigits())
    val symbols =
        NSNumberFormatter().apply {
            this.locale = locale
            numberStyle = NSNumberFormatterDecimalStyle
            usesGroupingSeparator = true
        }
    val decimalSeparator = symbols.decimalSeparator.firstOrNull() ?: return null
    val groupingSeparator = symbols.groupingSeparator.firstOrNull() ?: return null
    val secondaryGroupingSize = if (displaySettings?.numberFormat == COMMA_DOT_IN_NUMBER_FORMAT) 2 else 3
    return parseStrictMinorUnits(
        value = value,
        fractionDigits = fractionDigits,
        separators =
            DecimalSeparators(
                decimal = decimalSeparator,
                grouping = groupingSeparator,
                secondaryGroupingSize = secondaryGroupingSize,
            ),
    )?.let { storedHundredths(it, fractionDigits) }
}

private fun formatBudgetNumber(
    minorUnits: Long,
    displaySettings: BudgetDisplaySettings?,
    fractionDigits: Int,
    hideFraction: Boolean = displaySettings?.hideFraction == true,
): String {
    val visibleDigits = if (hideFraction) 0 else fractionDigits
    return formatBudgetNumber(roundForDisplay(minorUnits, visibleDigits).toDouble(), displaySettings, fractionDigits, hideFraction)
}

private fun formatBudgetNumber(
    minorUnits: Double,
    displaySettings: BudgetDisplaySettings?,
    fractionDigits: Int,
    hideFraction: Boolean = displaySettings?.hideFraction == true,
): String {
    val visibleDigits = if (hideFraction) 0 else fractionDigits
    val locale = numberLocale(displaySettings)
    val amount = minorUnits / 10.0.pow(STORED_AMOUNT_DIGITS.toDouble())
    return withNumberFormatter("decimal:$locale:$visibleDigits", {
        NSNumberFormatter().apply {
            this.locale = locale
            numberStyle = NSNumberFormatterDecimalStyle
            usesGroupingSeparator = true
            minimumFractionDigits = visibleDigits.toULong()
            maximumFractionDigits = visibleDigits.toULong()
        }
    }) { it.stringFromNumber(NSNumber(amount)) ?: "" }
}

private fun numberLocale(displaySettings: BudgetDisplaySettings?): NSLocale =
    when (displaySettings?.numberFormat) {
        COMMA_DOT_NUMBER_FORMAT -> NSLocale(localeIdentifier = "en_US")
        DOT_COMMA_NUMBER_FORMAT -> NSLocale(localeIdentifier = "de_DE")
        SPACE_COMMA_NUMBER_FORMAT -> NSLocale(localeIdentifier = "fr_FR")
        APOSTROPHE_DOT_NUMBER_FORMAT -> NSLocale(localeIdentifier = "de_CH")
        COMMA_DOT_IN_NUMBER_FORMAT -> NSLocale(localeIdentifier = "en_IN")
        else -> appFormattingLocale()
    }

private fun BudgetDisplaySettings?.currencyFractionDigits(): Int {
    if (this != null) return this.currencyFractionDigits
    val locale = appFormattingLocale()
    return withNumberFormatter("currency:$locale", {
        NSNumberFormatter().apply {
            this.locale = locale
            numberStyle = NSNumberFormatterCurrencyStyle
        }
    }) { it.maximumFractionDigits.toInt() }
}
