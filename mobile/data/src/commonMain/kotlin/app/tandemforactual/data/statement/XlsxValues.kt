package app.tandemforactual.data.statement

import app.tandemforactual.data.actual.civilFromDays
import app.tandemforactual.data.actual.daysFromCivil
import kotlin.math.abs
import kotlin.math.floor

private const val PRECISION = 15
private const val MAX_YEAR = 9999L
private const val YEAR_DIGITS = 4
private const val MAX_SERIAL = 3_000_000.0
private const val EPOCH_1904 = 1904L
private const val EPOCH_1900 = 1899L
private const val DECEMBER = 12L
private const val LAST_DAYS_OF_1899 = 30L

/** Built-in Excel number formats that show a date, including the East Asian locale ones, as Actual lists them. */
private val builtinDateFormats = (14..17) + 22 + (27..36) + (50..58)

private val notDateText = Regex("""\"[^\"]*\"|\[[^\]]*\]|[\\_*].""")

internal fun isBuiltinDateFormat(id: Int): Boolean = id in builtinDateFormats

/** Whether a custom format shows a date, ignoring quoted text, [colors] and escaped, spacing and fill characters. */
internal fun isDateFormatCode(code: String): Boolean = notDateText.replace(code, "").any { it in "dDyY" }

/** The day a date cell's serial number means, as `YYYY-MM-DD`. Its time of day is dropped. */
internal fun serialDate(
    serial: String,
    date1904: Boolean,
): String {
    val number = serial.toDoubleOrNull()?.takeIf { abs(it) < MAX_SERIAL } ?: throw XmlFormatException("bad date")
    val epoch = if (date1904) daysFromCivil(EPOCH_1904, 1, 1) else daysFromCivil(EPOCH_1900, DECEMBER, LAST_DAYS_OF_1899)
    val (year, month, day) = civilFromDays(epoch + floor(number).toLong())
    if (year !in 0..MAX_YEAR) throw XmlFormatException("bad date")
    return "${year.toString().padStart(YEAR_DIGITS, '0')}-${month.toString().padStart(2, '0')}-${day.toString().padStart(2, '0')}"
}

/**
 * A number cell as Excel shows it: 15 significant digits, which drops float noise such as 0.30000000000000004, written
 * without an exponent.
 */
internal fun spreadsheetNumber(value: String): String {
    val number = value.toDoubleOrNull()?.takeIf { it.isFinite() } ?: return value
    if (number == 0.0) return "0"
    val written = abs(number).toString()
    val mantissa = written.substringBefore('E').substringBefore('e')
    val exponent = written.substring(mantissa.length).drop(1).toIntOrNull() ?: 0
    val whole = mantissa.substringBefore('.')
    val all = whole + mantissa.substringAfter('.', "")
    val leading = all.indexOfFirst { it != '0' }
    // Where the decimal point falls, counted from the first digit that isn't zero.
    var point = whole.length + exponent - leading
    var digits = all.substring(leading)
    if (digits.length > PRECISION) {
        val kept = digits.take(PRECISION)
        digits = if (digits[PRECISION] >= '5') roundedUp(kept) else kept
        if (digits.length > PRECISION) point++
    }
    digits = digits.trimEnd('0')
    val plain =
        when {
            point <= 0 -> "0." + "0".repeat(-point) + digits
            point >= digits.length -> digits + "0".repeat(point - digits.length)
            else -> digits.substring(0, point) + "." + digits.substring(point)
        }
    return if (number < 0) "-$plain" else plain
}

private fun roundedUp(digits: String): String {
    val last = digits.indexOfLast { it != '9' }
    if (last < 0) return "1" + "0".repeat(digits.length)
    return digits.substring(0, last) + (digits[last] + 1) + "0".repeat(digits.length - last - 1)
}
