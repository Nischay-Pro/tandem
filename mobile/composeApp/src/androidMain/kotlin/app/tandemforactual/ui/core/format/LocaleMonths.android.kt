package app.tandemforactual.ui.core.format

import android.text.format.DateFormat as AndroidDateFormat
import app.tandemforactual.ui.core.FULL_MONTH_NAME_PATTERN
import app.tandemforactual.ui.core.MONTH_NAME_REFERENCE_YEAR
import app.tandemforactual.ui.core.SHORT_MONTH_NAME_PATTERN
import java.text.DateFormat
import java.text.SimpleDateFormat
import java.util.GregorianCalendar
import java.util.Locale

private const val ABBREVIATED_MONTH_LETTERS = 3
private const val FULL_MONTH_LETTERS = 4

internal actual fun platformFormatMonth(
    year: Int,
    month: Int,
    abbreviated: Boolean,
): String {
    val locale = Locale.getDefault()
    val format =
        cachedFormat(FormatKey("month", locale, defaultZone(), digits = if (abbreviated) 1 else 0)) {
            val template = if (abbreviated) "MMMy" else "MMMMy"
            val pattern =
                runCatching { AndroidDateFormat.getBestDateTimePattern(locale, template) }.getOrNull()
                    ?: fallbackMonthYearPattern(locale, abbreviated)
            SimpleDateFormat(pattern, locale).apply { calendar = GregorianCalendar(locale) }
        }
    return format.format(calendarDate(year, month, 1))
}

internal actual fun platformFormatMonthName(
    month: Int,
    abbreviated: Boolean,
): String {
    val pattern = if (abbreviated) SHORT_MONTH_NAME_PATTERN else FULL_MONTH_NAME_PATTERN
    return patternFormat(pattern, Locale.getDefault(), gregorian = true).format(calendarDate(MONTH_NAME_REFERENCE_YEAR, month, 1))
}

private sealed interface DatePatternPart {
    val pattern: String
}

private data class DatePatternField(
    val symbol: Char,
    val count: Int,
) : DatePatternPart {
    override val pattern: String = symbol.toString().repeat(count)
}

private data class DatePatternLiteral(
    override val pattern: String,
) : DatePatternPart

/**
 * Android's best-pattern API is unavailable in plain JVM host tests. Derive the host fallback from
 * the locale's long date pattern, retaining the locale's month/year order and any month/year unit
 * markers rather than assuming English ordering or spacing.
 */
private fun fallbackMonthYearPattern(
    locale: Locale,
    abbreviated: Boolean,
): String {
    val datePattern =
        (DateFormat.getDateInstance(DateFormat.LONG, locale) as? SimpleDateFormat)?.toPattern()
            ?: return if (abbreviated) "MMM y" else "MMMM y"
    val parts = parseDatePattern(datePattern)
    val monthIndex = parts.indexOfFirst { it is DatePatternField && it.symbol in "ML" }
    val yearIndex = parts.indexOfFirst { it is DatePatternField && it.symbol in "yYuUr" }
    if (monthIndex < 0 || yearIndex < 0) return if (abbreviated) "MMM y" else "MMMM y"

    val dayIndex = parts.indexOfFirst { it is DatePatternField && it.symbol in "dDFg" }
    val firstIndex = minOf(monthIndex, yearIndex)
    val lastIndex = maxOf(monthIndex, yearIndex)
    val hasDayBetweenMonthAndYear = dayIndex in (firstIndex + 1) until lastIndex
    val formattedMonth = formattedMonthField(parts, monthIndex, abbreviated)
    val fields = parts.mapIndexed { index, part -> if (index == monthIndex) formattedMonth else part.pattern }

    val monthYearPattern =
        if (hasDayBetweenMonthAndYear) {
            val dayConnector =
                (if (dayIndex < lastIndex) parts.subList(dayIndex + 1, lastIndex) else parts.subList(lastIndex + 1, dayIndex))
                    .filterIsInstance<DatePatternLiteral>()
                    .joinToString("") { it.pattern }
            val connector = if (dayConnector.any(Char::isLetter)) dayConnector else " "
            fields[firstIndex] + connector + fields[lastIndex]
        } else {
            fields.subList(firstIndex, lastIndex + 1).joinToString("")
        }
    return monthYearPattern + monthYearSuffix(parts, dayIndex, firstIndex, lastIndex)
}

private fun formattedMonthField(
    parts: List<DatePatternPart>,
    monthIndex: Int,
    abbreviated: Boolean,
): String {
    val monthField = parts[monthIndex] as DatePatternField
    val monthSuffix =
        parts
            .drop(monthIndex + 1)
            .takeWhile { it is DatePatternLiteral }
            .joinToString("") { it.pattern }
    val hasMonthUnit = monthSuffix.any(Char::isLetter)
    return if (monthField.count <= 2 && hasMonthUnit) {
        monthField.pattern
    } else {
        monthField.symbol.toString().repeat(if (abbreviated) ABBREVIATED_MONTH_LETTERS else FULL_MONTH_LETTERS)
    }
}

private fun monthYearSuffix(
    parts: List<DatePatternPart>,
    dayIndex: Int,
    firstIndex: Int,
    lastIndex: Int,
): String =
    if (dayIndex > lastIndex || dayIndex < firstIndex || dayIndex < 0) {
        parts
            .drop(lastIndex + 1)
            .takeWhile { it is DatePatternLiteral }
            .joinToString("") { it.pattern }
            .takeIf { literal -> dayIndex <= lastIndex || literal.any(Char::isLetter) }
            .orEmpty()
    } else {
        ""
    }

private fun parseDatePattern(pattern: String): List<DatePatternPart> {
    val parts = mutableListOf<DatePatternPart>()
    val literal = StringBuilder()
    var quoted = false
    var index = 0
    while (index < pattern.length) {
        val char = pattern[index]
        when {
            char == '\'' -> {
                literal.append(char)
                if (index + 1 < pattern.length && pattern[index + 1] == '\'') {
                    literal.append(pattern[index + 1])
                    index += 2
                } else {
                    quoted = !quoted
                    index++
                }
            }

            !quoted && char.isLetter() -> {
                if (literal.isNotEmpty()) {
                    parts += DatePatternLiteral(literal.toString())
                    literal.clear()
                }
                var end = index + 1
                while (end < pattern.length && pattern[end] == char) end++
                parts += DatePatternField(char, end - index)
                index = end
            }

            else -> {
                literal.append(char)
                index++
            }
        }
    }
    if (literal.isNotEmpty()) parts += DatePatternLiteral(literal.toString())
    return parts
}
