package app.tandemforactual.data.migration

private val WHITESPACE_REGEX = Regex("""\s+""")
private val CURRENCY_SYMBOLS_REGEX = Regex("""[$€£¥￥\s\u00A0\u202F]""")
private val US_GROUPED_NUMBER_REGEX = Regex("""^\d{1,3}(,\d{3})+(\.\d*)?$""")
private val EU_GROUPED_NUMBER_REGEX = Regex("""^\d{1,3}(\.\d{3})+(,\d*)?$""")
private val EU_PLAIN_DECIMAL_REGEX = Regex("""^\d*,\d{1,2}$""")
private const val MAX_WHOLE_MINOR = Long.MAX_VALUE / 100L - 1L
private const val MINOR_SCALE = 100L
private const val FNV_OFFSET_BASIS = 0xcbf29ce484222325uL
private const val FNV_PRIME = 0x100000001b3uL
private const val HEX_RADIX = 16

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
    /** [counterpart] is the receiving side when one line of the file describes a whole transfer. */
    data class Ok(
        val row: StagedTransaction,
        val counterpart: StagedTransaction? = null,
        /** Why the line's receiving side was left out, though its other side wasn't. */
        val counterpartSkipped: String? = null,
    ) : RowParseResult

    data class Skip(
        val reason: String,
    ) : RowParseResult
}

/** Builds a Mint row adapter from the CSV header row. */
class MintCsvAdapter(
    headers: List<String>,
    private val dateOrder: MigrationDateOrder = MigrationDateOrder.AUTO,
) {
    private val index = headerIndex(headers)
    private val occurrences = mutableMapOf<String, Int>()

    fun parse(cells: List<String>): RowParseResult {
        val date = parseMigrationDate(cell(cells, "date"), dateOrder) ?: return RowParseResult.Skip("invalid_date")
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
                income = isIncomeCategory(MigrationSource.MINT, category),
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
    private val dateOrder: MigrationDateOrder = MigrationDateOrder.AUTO,
) {
    private val index = headerIndex(headers)
    private val occurrences = mutableMapOf<String, Int>()

    fun parse(cells: List<String>): RowParseResult {
        val date = parseMigrationDate(cell(cells, "date"), dateOrder) ?: return RowParseResult.Skip("invalid_date")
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
                income = isIncomeCategory(MigrationSource.MONARCH, category),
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

/**
 * Strict decimal-to-hundredths parser (no floating point drift).
 * Supports US comma grouping (`"1,234.56"`, `"1,000"`) and European dot/space grouping or comma decimals
 * (`"12,50"`, `"1.234,56"`, `"1 234,56"`, `"1.234,567"`).
 * Rejects double signs, malformed groupings/separators, non-digit parts, and `Long` overflow.
 * Rounds half-up when a value has more than 2 fractional digits.
 */
internal fun parseMinorUnits(raw: String): Long? {
    val cleaned = raw.trim().replace(CURRENCY_SYMBOLS_REGEX, "")
    val (negative, unsignedRaw) = stripAmountSign(cleaned) ?: return null
    val normalized = normalizeGroupedNumber(unsignedRaw) ?: return null
    val absMinor = parseUnsignedMinor(normalized) ?: return null
    return if (negative) -absMinor else absMinor
}

private fun stripAmountSign(cleaned: String): Pair<Boolean, String>? {
    if (cleaned.isEmpty()) return null
    val result =
        when {
            cleaned.startsWith('(') && cleaned.endsWith(')') -> true to cleaned.substring(1, cleaned.length - 1)
            cleaned.startsWith('-') -> true to cleaned.substring(1)
            cleaned.startsWith('+') -> false to cleaned.substring(1)
            else -> false to cleaned
        }
    val body = result.second
    return if (body.isEmpty() || body.startsWith('-') || body.startsWith('+')) null else result
}

private fun normalizeGroupedNumber(value: String): String? =
    when {
        !value.contains(',') -> value
        US_GROUPED_NUMBER_REGEX.matches(value) -> value.replace(",", "")
        EU_GROUPED_NUMBER_REGEX.matches(value) -> value.replace(".", "").replace(",", ".")
        EU_PLAIN_DECIMAL_REGEX.matches(value) -> value.replace(",", ".")
        else -> null
    }

private fun parseUnsignedMinor(cleaned: String): Long? {
    val dot = cleaned.indexOf('.')
    val hasExtraDot = dot >= 0 && cleaned.indexOf('.', dot + 1) >= 0
    val wholeStr = if (dot >= 0) cleaned.substring(0, dot) else cleaned
    val fracStr = if (dot >= 0) cleaned.substring(dot + 1) else ""
    val validDigits = (wholeStr.isNotEmpty() || fracStr.isNotEmpty()) && wholeStr.all(Char::isDigit) && fracStr.all(Char::isDigit)
    val whole = if (!hasExtraDot && validDigits) wholeStr.ifEmpty { "0" }.toLongOrNull() else null
    if (whole == null || whole > MAX_WHOLE_MINOR) return null
    val baseCents = fracStr.padEnd(2, '0').substring(0, 2).toLong()
    val roundUp = if (fracStr.length > 2 && fracStr[2] >= '5') 1L else 0L
    return whole * MINOR_SCALE + baseCents + roundUp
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

internal fun occurrenceImportedId(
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
    var hash = FNV_OFFSET_BASIS
    for (ch in normalized) {
        hash = hash xor ch.code.toULong()
        hash *= FNV_PRIME
    }
    return "$prefix-${hash.toString(HEX_RADIX)}"
}
