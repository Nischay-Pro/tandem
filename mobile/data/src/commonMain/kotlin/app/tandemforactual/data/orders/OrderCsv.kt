package app.tandemforactual.data.orders

import app.tandemforactual.data.actual.ActualAmounts
import app.tandemforactual.data.calendar.CivilCalendar

/** A CSV file read into rows of cells, with the delimiter guessed from the header: a comma, semicolon or tab. */
fun readOrderCsv(text: String): List<List<String>> {
    val body = text.removePrefix("\uFEFF")
    val reader = CsvReader(csvDelimiter(body.substringBefore('\n')))
    var index = 0
    while (index < body.length) {
        index += reader.read(body, index)
    }
    return reader.finish()
}

private class CsvReader(
    private val delimiter: Char,
) {
    private val rows = mutableListOf<List<String>>()
    private val row = mutableListOf<String>()
    private val cell = StringBuilder()
    private var quoted = false

    fun read(
        body: String,
        index: Int,
    ): Int {
        val char = body[index]
        val escapedQuote = quoted && char == '"' && body.getOrNull(index + 1) == '"'
        if (escapedQuote) cell.append('"') else accept(char)
        return if (escapedQuote) 2 else 1
    }

    fun finish(): List<List<String>> {
        endRow()
        return rows
    }

    private fun accept(char: Char) {
        when {
            char == '"' && (quoted || cell.isBlank()) -> toggleQuote()
            quoted -> cell.append(char)
            char == delimiter -> endCell()
            char == '\n' -> endRow()
            char != '\r' -> cell.append(char)
        }
    }

    private fun toggleQuote() {
        if (!quoted) cell.clear()
        quoted = !quoted
    }

    private fun endCell() {
        row += cell.toString().trim()
        cell.clear()
    }

    private fun endRow() {
        endCell()
        if (row.any(String::isNotEmpty)) rows += row.toList()
        row.clear()
    }
}

private fun csvDelimiter(header: String): Char = listOf(',', ';', '\t').maxBy { delimiter -> header.count { it == delimiter } }

/** A header reduced to its letters and digits, lowercased, so `Order ID`, `order_id` and `OrderID` read the same. */
fun orderHeaderKey(header: String): String = header.lowercase().filter(Char::isLetterOrDigit)

/**
 * An amount in hundredths: `12.34`, `$1,234.56`, `1.234,56 €`, `1.234` (3-decimal rounded half-up to hundredths),
 * `'-5.00'` or `(5.00)`. A last separator followed by one or two digits is the decimal mark; three digits with a dot
 * (when no other dot/comma precedes it or after a thousands comma) is also treated as decimal rather than inflating 1,000×.
 */
fun parseOrderAmount(raw: String): Long? {
    val text = raw.trim().trim('\'', '"').trim()
    val number = text.filter { it.isDigit() || it == '.' || it == ',' }
    if (number.none(Char::isDigit) || number.count(Char::isDigit) > MAX_DIGITS) return null
    val negative = '-' in text || (text.startsWith("(") && text.endsWith(")"))
    val mark = number.indexOfLast { it == '.' || it == ',' }
    val decimals = if (mark >= 0) number.length - mark - 1 else 0
    val hundredths =
        if (hasDecimalMark(number, mark, decimals)) {
            scaledHundredths(number, mark)
        } else {
            number.filter(Char::isDigit).toLong() * ActualAmounts.MINOR_PER_MAJOR
        }
    return if (negative) -hundredths else hundredths
}

private fun hasDecimalMark(
    number: String,
    mark: Int,
    decimals: Int,
): Boolean {
    if (mark < 0) return false
    val threeDecimalDot = decimals == 3 && number[mark] == '.' && number.substring(0, mark).indexOf('.') < 0
    return decimals in 1..ActualAmounts.DECIMALS || threeDecimalDot
}

private fun scaledHundredths(
    number: String,
    mark: Int,
): Long {
    val whole =
        number
            .substring(0, mark)
            .filter(Char::isDigit)
            .ifEmpty { "0" }
            .toLong()
    val frac = number.substring(mark + 1)
    val baseCents = frac.padEnd(ActualAmounts.DECIMALS, '0').substring(0, ActualAmounts.DECIMALS).toLong()
    val roundUp = if (frac.length > ActualAmounts.DECIMALS && frac[ActualAmounts.DECIMALS] >= '5') 1L else 0L
    return whole * ActualAmounts.MINOR_PER_MAJOR + baseCents + roundUp
}

private val isoDate = Regex("""^(\d{4})[-/.](\d{1,2})[-/.](\d{1,2})""")
private val numericDate = Regex("""^(\d{1,2})([-/.])(\d{1,2})[-/.](\d{2,4})\b""")
private val dayMonthName = Regex("""^(\d{1,2})\.?\s+([A-Za-z]{3,})\.?,?\s+(\d{4})""")
private val monthNameDay = Regex("""^(?:[A-Za-z]+,?\s+)?([A-Za-z]{3,})\.?\s+(\d{1,2})(?:st|nd|rd|th)?,?\s+(\d{4})""")
private val monthNames = listOf("jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec")

private val dateReaders: List<Pair<Regex, (MatchResult.Destructured, Boolean) -> String?>> =
    listOf(
        isoDate to { (year, month, day): MatchResult.Destructured, _: Boolean -> civilDate(year.toInt(), month.toInt(), day.toInt()) },
        numericDate to ::numericOrderDate,
        dayMonthName to { (day, month, year): MatchResult.Destructured, _: Boolean -> namedDate(year, month, day) },
        monthNameDay to { (month, day, year): MatchResult.Destructured, _: Boolean -> namedDate(year, month, day) },
    )

/**
 * A date as `yyyy-MM-dd`: ISO dates and timestamps, `05/01/2024`, `01.05.2024`, `May 1, 2024` or `1 May 2024`. A
 * numeric date is read day first when [dayFirst] is set, when it uses dots, or when its first number can't be a month.
 */
fun parseOrderDate(
    raw: String,
    dayFirst: Boolean,
): String? {
    val text = raw.trim().trim('\'', '"').trim()
    val found = dateReaders.firstNotNullOfOrNull { (pattern, read) -> pattern.find(text)?.let { it to read } }
    return found?.let { (match, read) -> read(match.destructured, dayFirst) }
}

private fun numericOrderDate(
    parts: MatchResult.Destructured,
    dayFirst: Boolean,
): String? {
    val (first, separator, second, yearText) = parts
    val year = yearText.toInt().let { if (yearText.length == 2) TWO_DIGIT_YEAR_CENTURY + it else it }
    val swap = dayFirst || separator == "." || first.toInt() > CivilCalendar.MONTHS_PER_YEAR
    val readDayFirst = swap && second.toInt() <= CivilCalendar.MONTHS_PER_YEAR
    return if (readDayFirst) {
        civilDate(year, second.toInt(), first.toInt())
    } else {
        civilDate(year, first.toInt(), second.toInt())
    }
}

private fun namedDate(
    year: String,
    month: String,
    day: String,
): String? {
    val number = monthNames.indexOf(month.take(MONTH_NAME_LETTERS).lowercase()) + 1
    return if (number == 0) null else civilDate(year.toInt(), number, day.toInt())
}

private fun civilDate(
    year: Int,
    month: Int,
    day: Int,
): String? =
    if (year in MIN_YEAR..MAX_YEAR && CivilCalendar.isDate(year, month, day)) {
        "$year-${month.toString().padStart(2, '0')}-${day.toString().padStart(2, '0')}"
    } else {
        null
    }

private const val MAX_DIGITS = 13
private const val MIN_YEAR = 1990
private const val MAX_YEAR = 2099
private const val TWO_DIGIT_YEAR_CENTURY = 2000
private const val MONTH_NAME_LETTERS = 3
