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

/** Refuses a CSV without the columns every row of [source] is read from, so that nothing is made of it. */
fun requireMigrationColumns(
    headers: List<String>,
    source: MigrationSource,
) {
    val columns = headers.map { it.trim().lowercase() }
    val amounts = if (source == MigrationSource.YNAB) listOf("outflow", "inflow") else listOf("amount")
    require(columns.containsAll(amounts + "date")) { "The file doesn't have this export's columns" }
}

private fun isYnabHeader(cols: Set<String>): Boolean = "outflow" in cols && "inflow" in cols && "payee" in cols

private fun isFireflyHeader(cols: Set<String>): Boolean =
    "currency_code" in cols && ("source_name" in cols || "destination_name" in cols) && "type" in cols

private fun isSimplifiHeader(cols: Set<String>): Boolean =
    "payee" in cols && "amount" in cols && "account" in cols && "state" in cols && "tags" in cols

/**
 * YNAB `Register.csv` adapter.
 * Handles separate `Outflow`/`Inflow` columns, `Category Group/Category` hierarchy, `Flag` → `#flag-<color>`,
 * `Inflow: Ready to Assign` income, and `Transfer : <Account>` payee names. Uses per-key occurrence counters for stable re-import dedup.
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
        val rawCategory = cell(cells, "category group/category").ifEmpty { cell(cells, "category") }.ifEmpty { null }
        val readyToAssign = isYnabInflow(rawCategory)
        val category = if (readyToAssign) IMPORT_INCOME_CATEGORY else rawCategory
        val transfer = ynabTransfer(account, payee, date, amount)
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
                income = readyToAssign || isIncomeCategory(MigrationSource.YNAB, category),
                openingBalance = isOpeningBalancePayee(payee),
                transferAccount = transfer?.account,
                transferKey = transfer?.key,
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
                income = isIncomeCategory(MigrationSource.SIMPLIFI, category),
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

private fun headerIndexOf(headers: List<String>): Map<String, Int> =
    headers.mapIndexed { idx, name -> name.trim().lowercase() to idx }.toMap()
