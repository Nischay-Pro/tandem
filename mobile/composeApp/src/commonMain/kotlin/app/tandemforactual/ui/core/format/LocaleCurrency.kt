package app.tandemforactual.ui.core.format

import app.tandemforactual.data.store.BudgetDisplaySettings
import app.tandemforactual.ui.core.STORED_AMOUNT_DIGITS

/** An amount in the budget's format, or the phone's before the budget's settings are known. */
internal fun platformFormatCurrency(
    minorUnits: Long,
    displaySettings: BudgetDisplaySettings?,
): String = displaySettings?.let { formatBudgetMoney(minorUnits, it) } ?: platformFormatDeviceCurrency(minorUnits, null)

/** An amount as it is edited: the currency's decimals, or every stored one when those would round it, so it reads back unchanged. */
internal fun platformFormatDecimal(
    minorUnits: Long,
    displaySettings: BudgetDisplaySettings?,
): String {
    val currencyDigits = typedAmountDigits(displaySettings?.currencyFractionDigits ?: platformDeviceCurrencyDigits())
    val digits = if (roundForDisplay(minorUnits, currencyDigits) == minorUnits) currencyDigits else STORED_AMOUNT_DIGITS
    return displaySettings?.let { formatGroupedNumber(minorUnits, digits, budgetSeparators(it.numberFormat)) }
        ?: platformFormatDeviceDecimal(minorUnits, digits)
}

/** Reads an amount with up to the decimals Actual stores, whatever the currency's own, as Actual's amount fields do. */
internal fun platformParseDecimalMinorUnits(
    value: String,
    displaySettings: BudgetDisplaySettings?,
): Long? {
    val separators = displaySettings?.let { budgetSeparators(it.numberFormat) } ?: platformDeviceSeparators()
    return parseStrictMinorUnits(value = value, fractionDigits = STORED_AMOUNT_DIGITS, separators = separators)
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
