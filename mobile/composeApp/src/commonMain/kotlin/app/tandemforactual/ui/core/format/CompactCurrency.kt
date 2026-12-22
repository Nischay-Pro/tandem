package app.tandemforactual.ui.core.format

import app.tandemforactual.data.store.BudgetDisplaySettings
import app.tandemforactual.ui.core.HUNDREDTHS_PER_UNIT
import app.tandemforactual.ui.core.STORED_AMOUNT_DIGITS
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToLong

private val compactUnits = listOf(1_000_000_000.0 to "B", 1_000_000.0 to "M", 1_000.0 to "K")

/**
 * A short amount for chart axes, such as $2.5K, 2,5K€ or ₹1.2M, in the budget's number format and symbol placement. Actual writes
 * whole axis amounts with no abbreviation; Tandem shortens them to fit a phone.
 */
internal fun formatCompactReportCurrency(
    minorUnits: Long,
    displaySettings: BudgetDisplaySettings?,
): String {
    val minorPerMajor = 10.0.pow(STORED_AMOUNT_DIGITS)
    val major = minorUnits / minorPerMajor
    val unit = compactUnits.firstOrNull { (size, _) -> abs(major) >= size }
    if (unit == null) {
        val whole = minorUnits % minorPerMajor.toLong() == 0L
        return compactPart(minorUnits, displaySettings, if (whole) 0 else null)
    }
    val (size, suffix) = unit
    val hundredths = (major / size * HUNDREDTHS_PER_UNIT).roundToLong()
    val digits =
        when {
            hundredths % HUNDREDTHS_PER_UNIT == 0L -> 0
            hundredths % 10L == 0L -> 1
            else -> 2
        }
    val scaledMinor = (hundredths * minorPerMajor / HUNDREDTHS_PER_UNIT).roundToLong()
    val formatted = compactPart(scaledMinor, displaySettings, digits)
    val lastDigit = formatted.indexOfLast(Char::isDigit)
    return formatted.substring(0, lastDigit + 1) + suffix + formatted.substring(lastDigit + 1)
}

private fun compactPart(
    minorUnits: Long,
    displaySettings: BudgetDisplaySettings?,
    digits: Int?,
): String =
    displaySettings?.let { formatBudgetMoney(minorUnits, it, digits ?: it.visibleDecimals()) }
        ?: platformFormatDeviceCurrency(minorUnits, digits)
