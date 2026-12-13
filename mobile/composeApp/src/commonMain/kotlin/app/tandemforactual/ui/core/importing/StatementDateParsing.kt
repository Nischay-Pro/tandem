package app.tandemforactual.ui.core.importing

import app.tandemforactual.ui.core.COMPACT_DATE_LENGTH
import app.tandemforactual.ui.core.COMPACT_MONTH_END
import app.tandemforactual.ui.core.DATE_PARTS
import app.tandemforactual.ui.core.MAX_DAYS_PER_MONTH
import app.tandemforactual.ui.core.MAX_YEAR
import app.tandemforactual.ui.core.MONTHS_PER_YEAR
import app.tandemforactual.ui.core.PARSE_ERROR_EXCERPT_LENGTH
import app.tandemforactual.ui.core.YEARS_PER_CENTURY
import app.tandemforactual.ui.core.YEAR_LENGTH
import app.tandemforactual.ui.core.format.daysInMonth
import app.tandemforactual.ui.core.format.yearOf
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.accounts_import_date_invalid
import app.tandemforactual.ui.generated.resources.accounts_import_date_unreadable
import app.tandemforactual.ui.generated.resources.accounts_import_mixed_dates

internal fun parseStatementDate(
    value: String,
    order: StatementDateOrder,
): String {
    val dateText = withoutIsoTime(value)
    val numericText = dateText.substringBefore(' ')
    val yearFirst = yearFirstDate.matchEntire(numericText)
    if (yearFirst != null) {
        val result = formatIsoDate(yearFirst.groupValues[1].toInt(), yearFirst.groupValues[2].toInt(), yearFirst.groupValues[3].toInt())
        return result.also { validateDate(it, value) }
    }
    if (numericText.length >= COMPACT_DATE_LENGTH && numericText.take(COMPACT_DATE_LENGTH).all(Char::isDigit)) {
        val year = yearOf(numericText)
        val month = numericText.substring(YEAR_LENGTH, COMPACT_MONTH_END)
        val day = numericText.substring(COMPACT_MONTH_END, COMPACT_DATE_LENGTH)
        return "$year-$month-$day".also { validateDate(it, value) }
    }
    val monthNamed = parseMonthNamedDate(dateText)
    if (monthNamed != null) return monthNamed.also { validateDate(it, value) }
    val numeric = numericDate(dateText) ?: throw invalidDate(value)
    val month = if (order == StatementDateOrder.MONTH_DAY_YEAR) numeric.first else numeric.second
    val day = if (order == StatementDateOrder.MONTH_DAY_YEAR) numeric.second else numeric.first
    return formatIsoDate(numeric.year, month, day).also { validateDate(it, value) }
}

/**
 * The day/month order for a whole statement: the order its unambiguous dates show, or [selected] when every date reads
 * either way. A statement that shows both orders can't be read reliably.
 */
internal fun statementDateOrderFor(
    dates: List<String>,
    selected: StatementDateOrder,
): StatementDateOrder {
    val numericDates = dates.mapNotNull { numericDate(withoutIsoTime(it)) }
    val dayFirst = numericDates.any { it.first in DAY_ONLY_RANGE && it.second in MONTH_RANGE }
    val monthFirst = numericDates.any { it.second in DAY_ONLY_RANGE && it.first in MONTH_RANGE }
    return when {
        dayFirst && monthFirst -> {
            throw StatementImportParseException(Res.string.accounts_import_mixed_dates)
        }

        dayFirst -> {
            StatementDateOrder.DAY_MONTH_YEAR
        }

        monthFirst -> {
            StatementDateOrder.MONTH_DAY_YEAR
        }

        dates.any { dottedDate.matches(it.trim()) } -> {
            StatementDateOrder.DAY_MONTH_YEAR
        }

        else -> {
            selected
        }
    }
}

private val yearFirstDate = Regex("""^(\d{4})[-/.](\d{1,2})[-/.](\d{1,2})$""")

private val isoTime = Regex("(\\d)T.*$")

private fun withoutIsoTime(value: String): String = isoTime.replace(value.trim(), "\$1").trim()

private val dottedDate = Regex("""^\d{1,2}\.\d{1,2}\.\d{2,4}$""")

private data class NumericDate(
    val first: Int,
    val second: Int,
    val year: Int,
)

private val spaceAfterDateSeparator = Regex("""([./\\'-])\s+""")
private val numericDatePattern = Regex("""^(\d{1,2})[./\\-](\d{1,2})([./\\'-])(\d{2,4})$""")

/** “31/10/2026”, “10-31-26” or Quicken's “10/31'26” and “1/ 5'26”, before deciding which number is the month. */
private fun numericDate(dateText: String): NumericDate? {
    val compact = spaceAfterDateSeparator.replace(dateText, "\$1").substringBefore(' ')
    val match = numericDatePattern.matchEntire(compact) ?: return null
    val year = match.groupValues[4].toIntOrNull() ?: return null
    return NumericDate(
        match.groupValues[1].toInt(),
        match.groupValues[2].toInt(),
        fullYear(year, quickenYear = match.groupValues[3] == "'"),
    )
}

private fun fullYear(
    year: Int,
    quickenYear: Boolean,
): Int =
    when {
        year >= YEARS_PER_CENTURY -> year
        quickenYear || year < TWO_DIGIT_YEAR_PIVOT -> year + CURRENT_CENTURY_START
        else -> year + PREVIOUS_CENTURY_START
    }

private val monthNamedDateSeparators = Regex("[\\s,./-]+")
private val weekdayPrefixes = setOf("mon", "tue", "wed", "thu", "fri", "sat", "sun")

private fun parseMonthNamedDate(value: String): String? {
    val parts =
        value
            .split(monthNamedDateSeparators)
            .filter { it.isNotEmpty() && it.lowercase().take(WEEKDAY_PREFIX_LENGTH) !in weekdayPrefixes }
            .take(DATE_PARTS)
    if (parts.size != DATE_PARTS) return null
    val monthByName =
        mapOf(
            "jan" to 1,
            "january" to 1,
            "feb" to 2,
            "february" to 2,
            "mar" to 3,
            "march" to 3,
            "apr" to 4,
            "april" to 4,
            "may" to 5,
            "jun" to 6,
            "june" to 6,
            "jul" to 7,
            "july" to 7,
            "aug" to 8,
            "august" to 8,
            "sep" to 9,
            "sept" to 9,
            "september" to 9,
            "oct" to 10,
            "october" to 10,
            "nov" to 11,
            "november" to 11,
            "dec" to 12,
            "december" to 12,
        )
    val monthIndex = parts.indexOfFirst { token -> monthByName.containsKey(token.trimEnd('.').lowercase()) }
    if (monthIndex < 0) return null
    val month = monthByName.getValue(parts[monthIndex].trimEnd('.').lowercase())
    val numberParts = parts.filterIndexed { index, _ -> index != monthIndex }
    if (numberParts.size != 2) return null
    val yearToken = numberParts.last()
    val year = yearToken.trimEnd('\'').toIntOrNull() ?: return null
    val day = numberParts.first().trimEnd('\'').toIntOrNull() ?: return null
    return formatIsoDate(fullYear(year, quickenYear = false), month, day)
}

private fun invalidDate(value: String) =
    StatementImportParseException(Res.string.accounts_import_date_unreadable, value.take(PARSE_ERROR_EXCERPT_LENGTH))

private fun validateDate(
    isoDate: String,
    input: String,
) {
    try {
        validateIsoDate(isoDate)
    } catch (_: StatementImportParseException) {
        throw invalidDate(input)
    }
}

private fun formatIsoDate(
    year: Int,
    month: Int,
    day: Int,
): String = year.toString().padStart(YEAR_LENGTH, '0') + "-" + month.toString().padStart(2, '0') + "-" + day.toString().padStart(2, '0')

private fun validateIsoDate(value: String) {
    val parts = value.split('-')
    val year = parts.getOrNull(0)?.toIntOrNull() ?: 0
    val month = parts.getOrNull(1)?.toIntOrNull() ?: 0
    val day = parts.getOrNull(2)?.toIntOrNull() ?: 0
    val days = if (month in MONTH_RANGE) daysInMonth(year, month) else 0
    if (year !in 1..MAX_YEAR || day !in 1..days) throw StatementImportParseException(Res.string.accounts_import_date_invalid)
}

private const val TWO_DIGIT_YEAR_PIVOT = 50
private const val CURRENT_CENTURY_START = 2000
private const val PREVIOUS_CENTURY_START = 1900
private const val WEEKDAY_PREFIX_LENGTH = 3
private val MONTH_RANGE = 1..MONTHS_PER_YEAR
private val DAY_ONLY_RANGE = MONTHS_PER_YEAR + 1..MAX_DAYS_PER_MONTH
