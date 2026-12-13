package app.tandemforactual.ui.core.format

import app.tandemforactual.data.store.BudgetDisplaySettings
import app.tandemforactual.ui.core.STORED_AMOUNT_DIGITS

internal expect fun platformFormatCurrency(
    minorUnits: Long,
    displaySettings: BudgetDisplaySettings?,
): String

internal expect fun platformFormatReportCurrency(
    minorUnits: Long,
    currencyCode: String?,
    fractionDigits: Int?,
): String

internal expect fun platformFormatDecimal(
    minorUnits: Long,
    displaySettings: BudgetDisplaySettings?,
): String

internal expect fun platformParseDecimalMinorUnits(
    value: String,
    displaySettings: BudgetDisplaySettings?,
): Long?

internal fun formatCurrency(
    minorUnits: Long,
    displaySettings: BudgetDisplaySettings? = null,
): String = platformFormatCurrency(minorUnits, displaySettings)

internal fun formatReportCurrency(
    minorUnits: Long,
    displaySettings: BudgetDisplaySettings?,
): String =
    platformFormatReportCurrency(
        minorUnits,
        displaySettings?.currencyCode,
        displaySettings?.currencyFractionDigits,
    )

internal fun formatAmount(
    minorUnits: Long,
    displaySettings: BudgetDisplaySettings? = null,
): String = platformFormatDecimal(minorUnits, displaySettings)

internal fun parseAmountMinorUnits(
    value: String,
    displaySettings: BudgetDisplaySettings? = null,
): Long? = platformParseDecimalMinorUnits(value, displaySettings)

internal fun formatSignedCurrency(
    minorUnits: Long,
    displaySettings: BudgetDisplaySettings? = null,
): String {
    val formatted = formatCurrency(minorUnits, displaySettings)
    val showsAmount = formatted.any { (it.digitToIntOrNull() ?: 0) != 0 }
    return if (minorUnits > 0 && showsAmount) "+$formatted" else formatted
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
