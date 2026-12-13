package app.tandemforactual.ui.feature.transactions.receipt

import app.tandemforactual.ui.core.HUNDREDTHS_PER_UNIT
import app.tandemforactual.ui.core.MERCHANT_HEADER_LINES
import app.tandemforactual.ui.core.MIN_MERCHANT_LETTERS
import app.tandemforactual.ui.core.MONTHS_PER_YEAR
import app.tandemforactual.ui.core.format.daysInMonth

/** What Tandem read from a receipt photo. */
internal data class ScannedReceipt(
    val amountMinor: Long?,
    val merchant: String?,
    val date: String?,
) {
    val isEmpty get() = amountMinor == null && merchant == null && date == null
}

internal val money = Regex("""(?<![\d.,])(\d{1,3}(?:[,. ]\d{3})+|\d+)[.,](\d{2})(?![\d%])""")
private val totalWords =
    listOf(
        Regex(
            """\b(grand\s*total|amount\s*due|total\s*due|balance\s*due|total\s*to\s*pay|amount\s*paid|total\s*amount)\b""",
            RegexOption.IGNORE_CASE,
        ),
        Regex("""\b(total|totaal|summe|gesamt|montant|importe|totale)\b""", RegexOption.IGNORE_CASE),
        Regex("""\b(visa|mastercard|amex|debit|credit|card|cash|paid)\b""", RegexOption.IGNORE_CASE),
    )
private val notTotal =
    Regex("""\b(sub\s*-?\s*total|savings?|saved|discount|tax|vat|gst|tip|change|items?|qty|points)\b""", RegexOption.IGNORE_CASE)
private val notMerchant =
    Regex(
        """\b(receipt|invoice|welcome|thank|tel|phone|fax|www|http|store\s*#|order|table|server|cashier|date|time|copy|tax|vat|gst)\b|@|\.com\b""",
        RegexOption.IGNORE_CASE,
    )
private val months = listOf("jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec")
private val isoDate = Regex("""\b(20\d{2})[-/.](\d{1,2})[-/.](\d{1,2})\b""")
private val numericDate = Regex("""\b(\d{1,2})[-/.](\d{1,2})[-/.](\d{4}|\d{2})\b""")
private val dayMonthName = Regex("""\b(\d{1,2})(?:st|nd|rd|th)?[\s-]+([A-Za-z]{3,9})\.?,?[\s-]+(\d{4}|\d{2})\b""")
private val monthNameDay = Regex("""\b([A-Za-z]{3,9})\.?\s+(\d{1,2})(?:st|nd|rd|th)?,?\s+(\d{4})\b""")

/** Finds the total, the merchant and the purchase date in the lines read from a receipt, top to bottom. */
internal fun parseReceiptText(
    lines: List<String>,
    today: String,
): ScannedReceipt {
    val cleaned = lines.map { it.trim() }.filter { it.isNotEmpty() }
    return ScannedReceipt(receiptTotal(cleaned), receiptMerchant(cleaned), receiptDate(cleaned, today))
}

private fun amounts(line: String): List<Long> =
    money
        .findAll(line)
        .mapNotNull { match ->
            val whole = match.groupValues[1].filter(Char::isDigit).toLongOrNull() ?: return@mapNotNull null
            whole * HUNDREDTHS_PER_UNIT + match.groupValues[2].toLong()
        }.toList()

private fun receiptTotal(lines: List<String>): Long? {
    for (words in totalWords) {
        val found =
            lines.indices.mapNotNull { index ->
                val line = lines[index]
                if (!words.containsMatchIn(line) || notTotal.containsMatchIn(line)) return@mapNotNull null
                amounts(line).lastOrNull() ?: lines.getOrNull(index + 1)?.takeIf { amounts(it).size == 1 }?.let { amounts(it).single() }
            }
        found.filter { it > 0 }.maxOrNull()?.let { return it }
    }
    return lines.flatMap(::amounts).filter { it > 0 }.maxOrNull()
}

private fun receiptMerchant(lines: List<String>): String? =
    lines
        .take(MERCHANT_HEADER_LINES)
        .firstOrNull { line ->
            val letters = line.count(Char::isLetter)
            letters >= MIN_MERCHANT_LETTERS &&
                letters * 2 >= line.count { !it.isWhitespace() } &&
                !notMerchant.containsMatchIn(line) &&
                amounts(line).isEmpty()
        }?.replace(Regex("""\s+"""), " ")
        ?.trim('*', '-', '=', '#', ' ')
        ?.let { name -> if (name.none(Char::isLowerCase)) capitalizeWords(name) else name }
        ?.takeIf { it.length >= 2 }

internal fun capitalizeWords(name: String) =
    name.lowercase().split(' ').joinToString(" ") { word -> word.replaceFirstChar(Char::uppercaseChar) }

internal fun receiptDate(
    lines: List<String>,
    today: String,
): String? {
    val candidates = mutableListOf<String>()
    for (line in lines) {
        isoDate.findAll(line).forEach { m ->
            val (year, month, day) = m.destructured
            candidates += listOfNotNull(validDate(year, month, day))
        }
        numericDate.findAll(line).forEach { m ->
            val (a, b, y) = m.destructured
            val year = if (y.length == 2) "20$y" else y
            candidates += listOfNotNull(validDate(year, b, a), validDate(year, a, b)).distinct()
        }
        dayMonthName.findAll(line).forEach { m ->
            val (day, name, y) = m.destructured
            val month = monthNumber(name) ?: return@forEach
            val year = if (y.length == 2) "20$y" else y
            candidates += listOfNotNull(validDate(year, month.toString(), day))
        }
        monthNameDay.findAll(line).forEach { m ->
            val (name, day, year) = m.destructured
            val month = monthNumber(name) ?: return@forEach
            candidates += listOfNotNull(validDate(year, month.toString(), day))
        }
    }
    return candidates.filter { it <= today }.maxOrNull()
}

private fun monthNumber(name: String): Int? =
    months
        .indexOf(name.take(MONTH_ABBREVIATION_LENGTH).lowercase())
        .takeIf { it >= 0 && (name.length == MONTH_ABBREVIATION_LENGTH || fullMonth(it).startsWith(name.lowercase())) }
        ?.plus(1)

private fun fullMonth(index: Int) =
    listOf(
        "january",
        "february",
        "march",
        "april",
        "may",
        "june",
        "july",
        "august",
        "september",
        "october",
        "november",
        "december",
    )[index]

private fun validDate(
    year: String,
    month: String,
    day: String,
): String? {
    val y = year.toIntOrNull() ?: return null
    val m = month.toIntOrNull() ?: return null
    val d = day.toIntOrNull() ?: return null
    if (y !in FIRST_RECEIPT_YEAR..LAST_RECEIPT_YEAR || m !in 1..MONTHS_PER_YEAR) return null
    if (d !in 1..daysInMonth(y, m)) return null
    return "$y-${m.toString().padStart(2, '0')}-${d.toString().padStart(2, '0')}"
}

private const val MONTH_ABBREVIATION_LENGTH = 3
private const val FIRST_RECEIPT_YEAR = 2000
private const val LAST_RECEIPT_YEAR = 2099
