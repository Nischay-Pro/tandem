@file:Suppress("CyclomaticComplexMethod", "MagicNumber", "ReturnCount")

package app.tandemforactual.data.migration

/** Detects all supported migration CSV exports from normalized header names. */
fun detectAnyMigrationSource(headers: List<String>): MigrationSource? {
    detectMigrationSource(headers)?.let { return it }
    val cols = headers.map { it.trim().lowercase() }.toSet()
    return when {
        "outflow" in cols && "inflow" in cols && "payee" in cols -> MigrationSource.YNAB
        "currency_code" in cols && ("source_name" in cols || "destination_name" in cols) && "type" in cols -> MigrationSource.FIREFLY
        "payee" in cols && "amount" in cols && "account" in cols && ("state" in cols && "tags" in cols) -> MigrationSource.SIMPLIFI
        else -> null
    }
}

/**
 * YNAB `Register.csv` adapter.
 * Handles separate `Outflow`/`Inflow` columns, `Category Group/Category` hierarchy, `Flag` → `#flag-<color>`,
 * and `Transfer : <Account>` payee names. Uses per-key occurrence counters for stable re-import dedup.
 */
class YnabRegisterCsvAdapter(
    headers: List<String>,
) {
    private val index = headerIndexOf(headers)
    private val occurrences = mutableMapOf<String, Int>()

    fun parse(cells: List<String>): RowParseResult {
        val date = parseMigrationDate(cell(cells, "date")) ?: return RowParseResult.Skip("invalid_date")
        if (date < MIN_ACTUAL_DATE) return RowParseResult.Skip("date_before_1995")
        val outflow = parseMinorUnits(cell(cells, "outflow").ifEmpty { "0" }) ?: return RowParseResult.Skip("invalid_amount")
        val inflow = parseMinorUnits(cell(cells, "inflow").ifEmpty { "0" }) ?: return RowParseResult.Skip("invalid_amount")
        val amount = inflow - outflow
        val account = cell(cells, "account").ifEmpty { "Imported Account" }
        val payee = cell(cells, "payee").ifEmpty { null }
        val category = cell(cells, "category group/category").ifEmpty { cell(cells, "category") }.ifEmpty { null }
        val flag = cell(cells, "flag").ifEmpty { null }
        val flagTag = flag?.let { "flag-${it.lowercase()}" }.orEmpty()
        val notes = combineNotesAndTags(cell(cells, "memo"), flagTag)
        val cleared = cell(cells, "cleared").lowercase() != "uncleared"
        val importedId = occurrenceKeyId("ynab", account, date, amount, payee.orEmpty(), occurrences)
        return RowParseResult.Ok(
            StagedTransaction(
                source = MigrationSource.YNAB,
                accountName = account,
                dateIso = date,
                amountMinor = amount,
                payeeName = payee,
                importedPayee = payee,
                categoryName = category,
                notes = notes,
                importedId = importedId,
                cleared = cleared,
            ),
        )
    }

    private fun cell(
        cells: List<String>,
        name: String,
    ): String = index[name]?.let { cells.getOrNull(it) }?.trim().orEmpty()
}

/**
 * Quicken Simplifi CSV adapter.
 * Carries forward `date`, `account`, and `payee` from the last valid parent row onto split child rows
 * whose `date` cell is blank. A non-empty `date` starts a new parent boundary and never inherits from a prior parent.
 */
class SimplifiCsvAdapter(
    headers: List<String>,
) {
    private val index = headerIndexOf(headers)
    private val occurrences = mutableMapOf<String, Int>()
    private var lastDate: String? = null
    private var lastAccount: String? = null
    private var lastPayee: String? = null

    fun parse(cells: List<String>): RowParseResult {
        val rawDate = cell(cells, "date")
        val isParent = rawDate.isNotEmpty()
        val date: String
        val account: String
        val payee: String?
        if (isParent) {
            val parsed = parseMigrationDate(rawDate)
            if (parsed == null) {
                clearParent()
                return RowParseResult.Skip("invalid_date")
            }
            if (parsed < MIN_ACTUAL_DATE) {
                clearParent()
                return RowParseResult.Skip("date_before_1995")
            }
            date = parsed
            account = cell(cells, "account").ifEmpty { "Imported Account" }
            payee = cell(cells, "payee").ifEmpty { null }
        } else {
            date = lastDate ?: return RowParseResult.Skip("invalid_date")
            account = cell(cells, "account").ifEmpty { lastAccount ?: "Imported Account" }
            payee = cell(cells, "payee").ifEmpty { lastPayee }
        }
        val amount =
            parseMinorUnits(cell(cells, "amount")) ?: return RowParseResult.Skip("invalid_amount").also { if (isParent) clearParent() }
        if (isParent) {
            lastDate = date
            lastAccount = account
            lastPayee = payee
        }
        val category = cell(cells, "category").ifEmpty { null }
        val notes = combineNotesAndTags(cell(cells, "notes").ifEmpty { cell(cells, "memo") }, cell(cells, "tags"))
        val cleared = cell(cells, "state").lowercase() != "pending"
        val importedId = occurrenceKeyId("simplifi", account, date, amount, payee.orEmpty(), occurrences)
        return RowParseResult.Ok(
            StagedTransaction(
                source = MigrationSource.SIMPLIFI,
                accountName = account,
                dateIso = date,
                amountMinor = amount,
                payeeName = payee,
                importedPayee = payee,
                categoryName = category,
                notes = notes,
                importedId = importedId,
                cleared = cleared,
            ),
        )
    }

    private fun clearParent() {
        lastDate = null
        lastAccount = null
        lastPayee = null
    }

    private fun cell(
        cells: List<String>,
        name: String,
    ): String = index[name]?.let { cells.getOrNull(it) }?.trim().orEmpty()
}

/**
 * Firefly III CSV export adapter.
 * Maps `withdrawal` and `transfer` source legs as negative outflows, `deposit` as positive inflows,
 * prefers native `transaction_journal_id` / `internal_reference` for `imported_id`, and tracks distinct `currency_code` values.
 */
class FireflyCsvAdapter(
    headers: List<String>,
    private val expectedCurrency: String? = null,
) {
    private val index = headerIndexOf(headers)
    private val occurrences = mutableMapOf<String, Int>()
    val seenCurrencies: MutableSet<String> = mutableSetOf()

    fun parse(cells: List<String>): RowParseResult {
        val rawDate = cell(cells, "date").take(10)
        val date = parseMigrationDate(rawDate) ?: return RowParseResult.Skip("invalid_date")
        if (date < MIN_ACTUAL_DATE) return RowParseResult.Skip("date_before_1995")
        val rowCurrency = cell(cells, "currency_code").uppercase()
        if (rowCurrency.isNotEmpty()) {
            seenCurrencies += rowCurrency
            if (expectedCurrency != null && rowCurrency != expectedCurrency.uppercase()) {
                return RowParseResult.Skip("currency_mismatch")
            }
        }
        val rawAmount = parseMinorUnits(cell(cells, "amount")) ?: return RowParseResult.Skip("invalid_amount")
        val type = cell(cells, "type").lowercase()
        val amount =
            when (type) {
                "withdrawal", "transfer" -> -kotlin.math.abs(rawAmount)
                "deposit" -> kotlin.math.abs(rawAmount)
                else -> rawAmount
            }
        val account =
            when (type) {
                "deposit" -> cell(cells, "destination_name").ifEmpty { cell(cells, "source_name") }
                else -> cell(cells, "source_name").ifEmpty { cell(cells, "destination_name") }
            }.ifEmpty { "Imported Account" }
        val payee =
            when (type) {
                "deposit" -> cell(cells, "source_name")
                else -> cell(cells, "destination_name")
            }.ifEmpty { cell(cells, "description") }.ifEmpty { null }
        val category = cell(cells, "category").ifEmpty { cell(cells, "category_name") }.ifEmpty { null }
        val notes = combineNotesAndTags(cell(cells, "notes").ifEmpty { cell(cells, "description") }, cell(cells, "tags"))
        val nativeId =
            cell(cells, "transaction_journal_id")
                .ifEmpty { cell(cells, "journal_id") }
                .ifEmpty { cell(cells, "internal_reference") }
                .ifEmpty { null }
        val importedId =
            if (nativeId != null) {
                "firefly:$nativeId"
            } else {
                occurrenceKeyId("firefly", account, date, amount, payee.orEmpty(), occurrences)
            }
        return RowParseResult.Ok(
            StagedTransaction(
                source = MigrationSource.FIREFLY,
                accountName = account,
                dateIso = date,
                amountMinor = amount,
                payeeName = payee,
                importedPayee = payee,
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

private fun headerIndexOf(headers: List<String>): Map<String, Int> =
    headers.mapIndexed { idx, name -> name.trim().lowercase() to idx }.toMap()

private fun occurrenceKeyId(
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
