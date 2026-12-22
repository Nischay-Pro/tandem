package app.tandemforactual.ui.core.format

import app.tandemforactual.data.store.BudgetDisplaySettings
import app.tandemforactual.ui.core.STORED_AMOUNT_DIGITS

/** An amount in the budget's format, or the phone's before the budget's settings are known. */
internal fun platformFormatCurrency(
    minorUnits: Long,
    displaySettings: BudgetDisplaySettings?,
): String = displaySettings?.let { formatBudgetMoney(minorUnits, it) } ?: platformFormatDeviceCurrency(minorUnits, null)

/** An amount as it is edited: every stored decimal the currency allows, even when the budget hides fractions. */
internal fun platformFormatDecimal(
    minorUnits: Long,
    displaySettings: BudgetDisplaySettings?,
): String {
    val digits = typedAmountDigits(displaySettings?.currencyFractionDigits ?: platformDeviceCurrencyDigits())
    val shown = roundForDisplay(minorUnits, digits)
    return displaySettings?.let { formatGroupedNumber(shown, digits, budgetSeparators(it.numberFormat)) }
        ?: platformFormatDeviceDecimal(shown, digits)
}

internal fun platformParseDecimalMinorUnits(
    value: String,
    displaySettings: BudgetDisplaySettings?,
): Long? {
    val digits = typedAmountDigits(displaySettings?.currencyFractionDigits ?: platformDeviceCurrencyDigits())
    val separators = displaySettings?.let { budgetSeparators(it.numberFormat) } ?: platformDeviceSeparators()
    return parseStrictMinorUnits(value = value, fractionDigits = digits, separators = separators)?.let { storedHundredths(it, digits) }
}

internal fun formatCurrency(
    minorUnits: Long,
    displaySettings: BudgetDisplaySettings? = null,
): String = platformFormatCurrency(minorUnits, displaySettings)

/** A report figure: Actual's reports use the same `financial` format as the budget. */
internal fun formatReportCurrency(
    minorUnits: Long,
    displaySettings: BudgetDisplaySettings?,
): String = platformFormatCurrency(minorUnits, displaySettings)

internal fun formatAmount(
    minorUnits: Long,
    displaySettings: BudgetDisplaySettings? = null,
): String = platformFormatDecimal(minorUnits, displaySettings)

internal fun parseAmountMinorUnits(
    value: String,
    displaySettings: BudgetDisplaySettings? = null,
): Long? = platformParseDecimalMinorUnits(value, displaySettings)

/** Actual's `financial-with-sign`: a plus before any amount that isn't negative, zero included. */
internal fun formatSignedCurrency(
    minorUnits: Long,
    displaySettings: BudgetDisplaySettings? = null,
): String {
    val formatted = formatCurrency(minorUnits, displaySettings)
    return if (minorUnits >= 0) "+$formatted" else formatted
}

/** Hundredths rounded half away from zero to [visibleDigits] decimals, the way Actual rounds what it shows. */
internal fun roundForDisplay(
    hundredths: Long,
    visibleDigits: Int,
): Long {
    if (visibleDigits >= STORED_AMOUNT_DIGITS) return hundredths
    val step = if (visibleDigits <= 0) 100L else 10L
    val remainder = hundredths % step
    val truncated = hundredths - remainder
    return when {
        remainder * 2 >= step -> truncated + step
        remainder * 2 <= -step -> truncated - step
        else -> truncated
    }
}

/** Formats an amount the way the app does, for surfaces outside Compose such as widgets. */
fun formatBudgetCurrency(
    minorUnits: Long,
    displaySettings: BudgetDisplaySettings?,
): String = platformFormatCurrency(minorUnits, displaySettings)
