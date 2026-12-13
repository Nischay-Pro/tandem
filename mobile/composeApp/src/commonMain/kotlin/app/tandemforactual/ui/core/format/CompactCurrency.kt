package app.tandemforactual.ui.core.format

import app.tandemforactual.data.store.BudgetDisplaySettings
import app.tandemforactual.ui.core.HUNDREDTHS_PER_UNIT
import app.tandemforactual.ui.core.STORED_AMOUNT_DIGITS
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToLong

private val compactUnits = listOf(1_000_000_000.0 to "B", 1_000_000.0 to "M", 1_000.0 to "K")

/** A short currency amount for chart axes, such as $2.5K, 2,5K € or ₹1.2M, in the phone's number style. */
internal fun formatCompactReportCurrency(
    minorUnits: Long,
    displaySettings: BudgetDisplaySettings?,
): String {
    val minorPerMajor = 10.0.pow(STORED_AMOUNT_DIGITS)
    val major = minorUnits / minorPerMajor
    val unit = compactUnits.firstOrNull { (size, _) -> abs(major) >= size }
    if (unit == null) {
        val whole = minorUnits % minorPerMajor.toLong() == 0L
        return platformFormatReportCurrency(
            minorUnits,
            displaySettings?.currencyCode,
            if (whole) 0 else displaySettings?.currencyFractionDigits,
        )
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
    val formatted = platformFormatReportCurrency(scaledMinor, displaySettings?.currencyCode, digits)
    val lastDigit = formatted.indexOfLast(Char::isDigit)
    return formatted.substring(0, lastDigit + 1) + suffix + formatted.substring(lastDigit + 1)
}
