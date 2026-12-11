package app.tandemforactual.data.orders

/** A CSV file read into rows of cells, with the delimiter guessed from the header: a comma, semicolon or tab. */
fun readOrderCsv(text: String): List<List<String>> {
    val body = text.removePrefix("\uFEFF")
    val delimiter = csvDelimiter(body.substringBefore('\n'))
    val rows = mutableListOf<List<String>>()
    val row = mutableListOf<String>()
    val cell = StringBuilder()
    var quoted = false
    var index = 0
    while (index < body.length) {
        val char = body[index]
        when {
            quoted && char == '"' && body.getOrNull(index + 1) == '"' -> {
                cell.append('"')
                index++
            }

            char == '"' && (quoted || cell.isBlank()) -> {
                if (!quoted) cell.clear()
                quoted = !quoted
            }

            quoted -> {
                cell.append(char)
            }

            char == delimiter -> {
                row += cell.toString().trim()
                cell.clear()
            }

            char == '\n' -> {
                row += cell.toString().trim()
                cell.clear()
                if (row.any(String::isNotEmpty)) rows += row.toList()
                row.clear()
            }

            char != '\r' -> {
                cell.append(char)
            }
        }
        index++
    }
    row += cell.toString().trim()
    if (row.any(String::isNotEmpty)) rows += row.toList()
    return rows
}

private fun csvDelimiter(header: String): Char = listOf(',', ';', '\t').maxBy { delimiter -> header.count { it == delimiter } }

/** A header reduced to its letters and digits, lowercased, so `Order ID`, `order_id` and `OrderID` read the same. */
fun orderHeaderKey(header: String): String = header.lowercase().filter(Char::isLetterOrDigit)

/**
 * An amount in hundredths: `12.34`, `$1,234.56`, `1.234,56 €`, `'-5.00'` or `(5.00)`. A last separator followed by one or
 * two digits is the decimal mark; any other separator groups thousands. Null when there are no digits.
 */
fun parseOrderAmount(raw: String): Long? {
    val text = raw.trim().trim('\'', '"').trim()
    val number = text.filter { it.isDigit() || it == '.' || it == ',' }
    if (number.none(Char::isDigit) || number.count(Char::isDigit) > MAX_DIGITS) return null
    val negative = '-' in text || (text.startsWith("(") && text.endsWith(")"))
    val mark = number.indexOfLast { it == '.' || it == ',' }
    val decimals = if (mark >= 0) number.length - mark - 1 else 0
    val hundredths =
        if (mark >= 0 && decimals in 1..2) {
            val whole =
                number
                    .substring(0, mark)
                    .filter(Char::isDigit)
                    .ifEmpty { "0" }
                    .toLong()
            whole * 100 + number.substring(mark + 1).padEnd(2, '0').toLong()
        } else {
            number.filter(Char::isDigit).toLong() * 100
        }
    return if (negative) -hundredths else hundredths
}

private val isoDate = Regex("""^(\d{4})[-/.](\d{1,2})[-/.](\d{1,2})""")
private val numericDate = Regex("""^(\d{1,2})([-/.])(\d{1,2})[-/.](\d{2,4})\b""")
private val dayMonthName = Regex("""^(\d{1,2})\.?\s+([A-Za-z]{3,})\.?,?\s+(\d{4})""")
private val monthNameDay = Regex("""^(?:[A-Za-z]+,?\s+)?([A-Za-z]{3,})\.?\s+(\d{1,2})(?:st|nd|rd|th)?,?\s+(\d{4})""")
private val monthNames = listOf("jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec")

/**
 * A date as `yyyy-MM-dd`: ISO dates and timestamps, `05/01/2024`, `01.05.2024`, `May 1, 2024` or `1 May 2024`. A
 * numeric date is read day first when [dayFirst] is set, when it uses dots, or when its first number can't be a month.
 */
fun parseOrderDate(
    raw: String,
    dayFirst: Boolean,
): String? {
    val text = raw.trim().trim('\'', '"').trim()
    isoDate.find(text)?.destructured?.let { (year, month, day) -> return civilDate(year.toInt(), month.toInt(), day.toInt()) }
    numericDate.find(text)?.destructured?.let { (first, separator, second, yearText) ->
        val year = yearText.toInt().let { if (yearText.length == 2) 2000 + it else it }
        val swap = dayFirst || separator == "." || first.toInt() > 12
        val readDayFirst = swap && second.toInt() <= 12
        return if (readDayFirst) {
            civilDate(year, second.toInt(), first.toInt())
        } else {
            civilDate(year, first.toInt(), second.toInt())
        }
    }
    dayMonthName.find(text)?.destructured?.let { (day, month, year) -> return namedDate(year, month, day) }
    monthNameDay.find(text)?.destructured?.let { (month, day, year) -> return namedDate(year, month, day) }
    return null
}

private fun namedDate(
    year: String,
    month: String,
    day: String,
): String? {
    val number = monthNames.indexOf(month.take(3).lowercase()) + 1
    return if (number == 0) null else civilDate(year.toInt(), number, day.toInt())
}

private fun civilDate(
    year: Int,
    month: Int,
    day: Int,
): String? {
    if (year !in MIN_YEAR..MAX_YEAR || month !in 1..12 || day !in 1..daysIn(year, month)) return null
    return "$year-${month.toString().padStart(2, '0')}-${day.toString().padStart(2, '0')}"
}

private fun daysIn(
    year: Int,
    month: Int,
): Int =
    when (month) {
        2 -> if (year % 4 == 0 && (year % 100 != 0 || year % 400 == 0)) 29 else 28
        4, 6, 9, 11 -> 30
        else -> 31
    }

private const val MAX_DIGITS = 13
private const val MIN_YEAR = 1990
private const val MAX_YEAR = 2099
