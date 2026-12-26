package app.tandemforactual.data.migration

/** Detects all supported migration CSV exports from normalized header names. */
fun detectAnyMigrationSource(headers: List<String>): MigrationSource? {
    detectMigrationSource(headers)?.let { return it }
    val cols = headers.map { it.trim().lowercase() }.toSet()
    return when {
        isYnabHeader(cols) -> MigrationSource.YNAB
        isFireflyHeader(cols) -> MigrationSource.FIREFLY
        isSimplifiHeader(cols) -> MigrationSource.SIMPLIFI
        else -> null
    }
}

private fun isYnabHeader(cols: Set<String>): Boolean = "outflow" in cols && "inflow" in cols && "payee" in cols

private fun isFireflyHeader(cols: Set<String>): Boolean =
    "currency_code" in cols && ("source_name" in cols || "destination_name" in cols) && "type" in cols

private fun isSimplifiHeader(cols: Set<String>): Boolean =
    "payee" in cols && "amount" in cols && "account" in cols && "state" in cols && "tags" in cols

/**
 * YNAB `Register.csv` adapter.
 * Handles separate `Outflow`/`Inflow` columns, `Category Group/Category` hierarchy, `Flag` → `#flag-<color>`,
 * and `Transfer : <Account>` payee names. Uses per-key occurrence counters for stable re-import dedup.
 */
class YnabRegisterCsvAdapter(
    headers: List<String>,
    private val dateOrder: MigrationDateOrder = MigrationDateOrder.AUTO,
) {
    private val index = headerIndexOf(headers)
    private val occurrences = mutableMapOf<String, Int>()

    fun parse(cells: List<String>): RowParseResult {
        val date = parseMigrationDate(cell(cells, "date"), dateOrder) ?: return RowParseResult.Skip("invalid_date")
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
        val importedId = occurrenceImportedId("ynab", account, date, amount, payee.orEmpty(), occurrences)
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
    private val dateOrder: MigrationDateOrder = MigrationDateOrder.AUTO,
) {
    private val index = headerIndexOf(headers)
    private val occurrences = mutableMapOf<String, Int>()
    private var lastDate: String? = null
    private var lastAccount: String? = null
    private var lastPayee: String? = null

    fun parse(cells: List<String>): RowParseResult {
        val rawDate = cell(cells, "date")
        val isParent = rawDate.isNotEmpty()
        val resolved = if (isParent) resolveParentRow(cells, rawDate) else resolveChildRow(cells)
        return when (resolved) {
            is ResolvedRow.Skip -> resolved.result
            is ResolvedRow.Ok -> buildRow(cells, isParent, resolved.date, resolved.account, resolved.payee)
        }
    }

    private fun resolveParentRow(
        cells: List<String>,
        rawDate: String,
    ): ResolvedRow {
        val parsed = parseMigrationDate(rawDate, dateOrder)
        return when {
            parsed == null -> {
                clearParent()
                ResolvedRow.Skip(RowParseResult.Skip("invalid_date"))
            }

            parsed < MIN_ACTUAL_DATE -> {
                clearParent()
                ResolvedRow.Skip(RowParseResult.Skip("date_before_1995"))
            }

            else -> {
                ResolvedRow.Ok(parsed, cell(cells, "account").ifEmpty { "Imported Account" }, cell(cells, "payee").ifEmpty { null })
            }
        }
    }

    private fun resolveChildRow(cells: List<String>): ResolvedRow {
        val inheritedDate = lastDate ?: return ResolvedRow.Skip(RowParseResult.Skip("invalid_date"))
        val account = cell(cells, "account").ifEmpty { lastAccount ?: "Imported Account" }
        val payee = cell(cells, "payee").ifEmpty { lastPayee }
        return ResolvedRow.Ok(inheritedDate, account, payee)
    }

    private fun buildRow(
        cells: List<String>,
        isParent: Boolean,
        date: String,
        account: String,
        payee: String?,
    ): RowParseResult {
        val amount =
            parseMinorUnits(cell(cells, "amount"))
                ?: return RowParseResult.Skip("invalid_amount").also { if (isParent) clearParent() }
        if (isParent) {
            lastDate = date
            lastAccount = account
            lastPayee = payee
        }
        val category = cell(cells, "category").ifEmpty { null }
        val notes = combineNotesAndTags(cell(cells, "notes").ifEmpty { cell(cells, "memo") }, cell(cells, "tags"))
        val cleared = cell(cells, "state").lowercase() != "pending"
        val importedId = occurrenceImportedId("simplifi", account, date, amount, payee.orEmpty(), occurrences)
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

    private sealed interface ResolvedRow {
        data class Ok(
            val date: String,
            val account: String,
            val payee: String?,
        ) : ResolvedRow

        data class Skip(
            val result: RowParseResult.Skip,
        ) : ResolvedRow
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
    private val dateOrder: MigrationDateOrder = MigrationDateOrder.AUTO,
) {
    private val index = headerIndexOf(headers)
    private val occurrences = mutableMapOf<String, Int>()
    val seenCurrencies: MutableSet<String> = mutableSetOf()

    fun parse(cells: List<String>): RowParseResult {
        val rawDate = cell(cells, "date").take(ISO_DATE_LENGTH)
        val date = parseMigrationDate(rawDate, dateOrder)
        val skipReason =
            when {
                date == null -> "invalid_date"
                date < MIN_ACTUAL_DATE -> "date_before_1995"
                currencyMismatch(cell(cells, "currency_code")) -> "currency_mismatch"
                else -> null
            }
        if (skipReason != null) return RowParseResult.Skip(skipReason)
        val rawAmount = parseMinorUnits(cell(cells, "amount")) ?: return RowParseResult.Skip("invalid_amount")
        val type = cell(cells, "type").lowercase()
        val amount = fireflyAmount(rawAmount, type)
        val account = fireflyAccount(cells, type)
        val payee = fireflyPayee(cells, type)
        val category = cell(cells, "category").ifEmpty { cell(cells, "category_name") }.ifEmpty { null }
        val notes = combineNotesAndTags(cell(cells, "notes").ifEmpty { cell(cells, "description") }, cell(cells, "tags"))
        val nativeId =
            cell(cells, "transaction_journal_id")
                .ifEmpty { cell(cells, "journal_id") }
                .ifEmpty { cell(cells, "internal_reference") }
                .ifEmpty { null }
        val importedId =
            nativeId?.let { "firefly:$it" } ?: occurrenceImportedId("firefly", account, date!!, amount, payee.orEmpty(), occurrences)
        return RowParseResult.Ok(
            StagedTransaction(
                source = MigrationSource.FIREFLY,
                accountName = account,
                dateIso = date!!,
                amountMinor = amount,
                payeeName = payee,
                importedPayee = payee,
                categoryName = category,
                notes = notes,
                importedId = importedId,
            ),
        )
    }

    private fun currencyMismatch(raw: String): Boolean {
        val code = raw.uppercase()
        if (code.isEmpty()) return false
        seenCurrencies += code
        return expectedCurrency != null && code != expectedCurrency.uppercase()
    }

    private fun fireflyAmount(
        rawAmount: Long,
        type: String,
    ): Long =
        when (type) {
            "withdrawal", "transfer" -> -kotlin.math.abs(rawAmount)
            "deposit" -> kotlin.math.abs(rawAmount)
            else -> rawAmount
        }

    private fun fireflyAccount(
        cells: List<String>,
        type: String,
    ): String =
        when (type) {
            "deposit" -> cell(cells, "destination_name").ifEmpty { cell(cells, "source_name") }
            else -> cell(cells, "source_name").ifEmpty { cell(cells, "destination_name") }
        }.ifEmpty { "Imported Account" }

    private fun fireflyPayee(
        cells: List<String>,
        type: String,
    ): String? =
        when (type) {
            "deposit" -> cell(cells, "source_name")
            else -> cell(cells, "destination_name")
        }.ifEmpty { cell(cells, "description") }.ifEmpty { null }

    private fun cell(
        cells: List<String>,
        name: String,
    ): String = index[name]?.let { cells.getOrNull(it) }?.trim().orEmpty()
}

private fun headerIndexOf(headers: List<String>): Map<String, Int> =
    headers.mapIndexed { idx, name -> name.trim().lowercase() to idx }.toMap()
