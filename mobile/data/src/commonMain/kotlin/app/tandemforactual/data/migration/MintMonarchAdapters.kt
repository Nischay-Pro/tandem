@file:Suppress("ComplexCondition", "CyclomaticComplexMethod", "MagicNumber", "ReturnCount", "StringShouldBeRawString")

package app.tandemforactual.data.migration

private val WHITESPACE_REGEX = Regex("\\s+")
private val CURRENCY_SYMBOLS_REGEX = Regex("[$€£¥￥\\s]")
private val US_GROUPED_NUMBER_REGEX = Regex("^\\d{1,3}(,\\d{3})+(\\.\\d*)?$")
private const val MAX_WHOLE_MINOR = Long.MAX_VALUE / 100L - 1L

/** Detects Mint or Monarch CSV exports from normalized header names. */
fun detectMigrationSource(headers: List<String>): MigrationSource? {
    val cols = headers.map { it.trim().lowercase() }.toSet()
    return when {
        "transaction type" in cols && "account name" in cols && "original description" in cols -> MigrationSource.MINT
        "merchant" in cols && "original statement" in cols && "amount" in cols -> MigrationSource.MONARCH
        else -> null
    }
}

/** Parses one Mint or Monarch CSV row using a header-index map. */
sealed interface RowParseResult {
    data class Ok(
        val row: StagedTransaction,
    ) : RowParseResult

    data class Skip(
        val reason: String,
    ) : RowParseResult
}

/** Builds a Mint row adapter from the CSV header row. */
class MintCsvAdapter(
    headers: List<String>,
) {
    private val index = headerIndex(headers)
    private val occurrences = mutableMapOf<String, Int>()

    fun parse(cells: List<String>): RowParseResult {
        val date = parseMigrationDate(cell(cells, "date")) ?: return RowParseResult.Skip("invalid_date")
        if (date < MIN_ACTUAL_DATE) return RowParseResult.Skip("date_before_1995")
        val rawAmount = parseMinorUnits(cell(cells, "amount")) ?: return RowParseResult.Skip("invalid_amount")
        val amount =
            when (cell(cells, "transaction type").lowercase()) {
                "debit" -> -kotlin.math.abs(rawAmount)
                "credit" -> kotlin.math.abs(rawAmount)
                else -> rawAmount
            }
        val account = cell(cells, "account name").ifEmpty { "Imported Account" }
        val payee = cell(cells, "description").ifEmpty { null }
        val original = cell(cells, "original description").ifEmpty { payee }
        val category = cell(cells, "category").ifEmpty { null }
        val notes = combineNotesAndTags(cell(cells, "notes"), cell(cells, "labels"))
        val importedId = occurrenceImportedId("mint", account, date, amount, payee.orEmpty(), occurrences)
        return RowParseResult.Ok(
            StagedTransaction(
                source = MigrationSource.MINT,
                accountName = account,
                dateIso = date,
                amountMinor = amount,
                payeeName = payee,
                importedPayee = original,
                categoryName = category,
                notes = notes,
                importedId = importedId,
            ),
        )
    }

    private fun cell(
        cells: List<String>,
        name: String,
    ): String = index[name]?.let { cells.getOrNull(it) }?.trim().orEmpty()
}

/** Builds a Monarch Money row adapter from the CSV header row. */
class MonarchCsvAdapter(
    headers: List<String>,
) {
    private val index = headerIndex(headers)
    private val occurrences = mutableMapOf<String, Int>()

    fun parse(cells: List<String>): RowParseResult {
        val date = parseMigrationDate(cell(cells, "date")) ?: return RowParseResult.Skip("invalid_date")
        if (date < MIN_ACTUAL_DATE) return RowParseResult.Skip("date_before_1995")
        val amount = parseMinorUnits(cell(cells, "amount")) ?: return RowParseResult.Skip("invalid_amount")
        val account = cell(cells, "account").ifEmpty { "Imported Account" }
        val payee = cell(cells, "merchant").ifEmpty { null }
        val original = cell(cells, "original statement").ifEmpty { payee }
        val category = cell(cells, "category").ifEmpty { null }
        val notes = combineNotesAndTags(cell(cells, "notes"), cell(cells, "tags"))
        val nativeId = cell(cells, "transaction id").ifEmpty { null }
        val importedId =
            if (nativeId != null) {
                "monarch:$nativeId"
            } else {
                occurrenceImportedId("monarch", account, date, amount, payee.orEmpty(), occurrences)
            }
        return RowParseResult.Ok(
            StagedTransaction(
                source = MigrationSource.MONARCH,
                accountName = account,
                dateIso = date,
                amountMinor = amount,
                payeeName = payee,
                importedPayee = original,
                categoryName = category,
                notes = notes,
                importedId = importedId,
            ),
        )
    }

    private fun cell(
        cells: List<String>,
        name: String,
    ): String = index[name]?.let { cells.getOrNull(it) }?.trim().orEmpty()
}

private fun headerIndex(headers: List<String>): Map<String, Int> =
    headers.mapIndexed { idx, name -> name.trim().lowercase() to idx }.toMap()

internal fun parseMigrationDate(raw: String): String? {
    val trimmed = raw.trim()
    if (trimmed.length == 10 && trimmed[4] == '-' && trimmed[7] == '-') {
        val y = trimmed.substring(0, 4)
        val m = trimmed.substring(5, 7)
        val d = trimmed.substring(8, 10)
        return trimmed.takeIf { isValidDateParts(y, m, d) }
    }
    val parts = trimmed.split('/')
    if (parts.size == 3 && parts[0].length in 1..2 && parts[1].length in 1..2 && parts[2].length == 4) {
        val m = parts[0].padStart(2, '0')
        val d = parts[1].padStart(2, '0')
        val y = parts[2]
        if (isValidDateParts(y, m, d)) return "$y-$m-$d"
    }
    return null
}

private fun isValidDateParts(
    year: String,
    month: String,
    day: String,
): Boolean {
    if (!year.all(Char::isDigit) || !month.all(Char::isDigit) || !day.all(Char::isDigit)) return false
    val y = year.toIntOrNull() ?: return false
    val m = month.toIntOrNull() ?: return false
    val d = day.toIntOrNull() ?: return false
    if (y !in 1900..2100 || m !in 1..12) return false
    return d in 1..daysInMonth(y, m)
}

private fun daysInMonth(
    year: Int,
    month: Int,
): Int =
    when (month) {
        2 -> if ((year % 4 == 0 && year % 100 != 0) || year % 400 == 0) 29 else 28
        4, 6, 9, 11 -> 30
        else -> 31
    }

/**
 * Strict decimal-to-hundredths parser (no floating point drift).
 * Supports valid US comma grouping (including whole dollars like `"1,000"`).
 * Rejects double signs, malformed groupings/separators, non-digit parts, European commas, and `Long` overflow.
 * Rounds half-up when a value has more than 2 fractional digits.
 */
internal fun parseMinorUnits(raw: String): Long? {
    var cleaned = raw.trim().replace(CURRENCY_SYMBOLS_REGEX, "")
    if (cleaned.isEmpty()) return null
    var negative = false
    if (cleaned.startsWith('(') && cleaned.endsWith(')')) {
        negative = true
        cleaned = cleaned.substring(1, cleaned.length - 1)
    } else if (cleaned.startsWith('-')) {
        negative = true
        cleaned = cleaned.substring(1)
    } else if (cleaned.startsWith('+')) {
        cleaned = cleaned.substring(1)
    }
    if (cleaned.isEmpty() || cleaned.startsWith('-') || cleaned.startsWith('+')) return null
    if (cleaned.contains(',')) {
        if (!US_GROUPED_NUMBER_REGEX.matches(cleaned)) return null
        cleaned = cleaned.replace(",", "")
    }
    val dot = cleaned.indexOf('.')
    if (dot >= 0 && cleaned.indexOf('.', dot + 1) >= 0) return null
    val wholeStr = if (dot >= 0) cleaned.substring(0, dot) else cleaned
    val fracStr = if (dot >= 0) cleaned.substring(dot + 1) else ""
    if (wholeStr.isEmpty() && fracStr.isEmpty()) return null
    if (!wholeStr.all(Char::isDigit) || !fracStr.all(Char::isDigit)) return null
    val whole = wholeStr.ifEmpty { "0" }.toLongOrNull() ?: return null
    if (whole > MAX_WHOLE_MINOR) return null
    val baseCents = fracStr.padEnd(2, '0').substring(0, 2).toLong()
    val roundUp = if (fracStr.length > 2 && fracStr[2] >= '5') 1L else 0L
    val absMinor = whole * 100L + baseCents + roundUp
    return if (negative) -absMinor else absMinor
}

internal fun combineNotesAndTags(
    notes: String,
    rawTags: String,
): String? {
    val tags =
        rawTags
            .split(',', ';')
            .map { it.trim().trimStart('#').replace(WHITESPACE_REGEX, "-") }
            .filter { it.isNotEmpty() }
            .joinToString(" ") { "#$it" }
    val combined = listOf(notes.trim(), tags).filter { it.isNotEmpty() }.joinToString(" ")
    return combined.ifEmpty { null }
}

private fun occurrenceImportedId(
    prefix: String,
    account: String,
    date: String,
    amount: Long,
    payee: String,
    occurrences: MutableMap<String, Int>,
): String {
    val key = "$account\u0000$date\u0000$amount\u0000${payee.lowercase()}"
    val index = occurrences.getOrPut(key) { 0 }
    occurrences[key] = index + 1
    val normalized = "$key\u0000$index"
    var hash = 0xcbf29ce484222325uL
    for (ch in normalized) {
        hash = hash xor ch.code.toULong()
        hash *= 0x100000001b3uL
    }
    return "$prefix-${hash.toString(16)}"
}
