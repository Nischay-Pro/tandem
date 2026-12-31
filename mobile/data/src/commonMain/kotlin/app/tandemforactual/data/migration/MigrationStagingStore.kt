package app.tandemforactual.data.migration

import app.tandemforactual.data.actual.ActualDatabase

/**
 * SQLite staging table for whole-budget migrations. Mirrors Tandem's `budget_snapshot_records` pattern:
 * rows stream in one at a time, and downstream steps read back in [MIGRATION_BATCH_SIZE] (500-row) keyset pages
 * so peak heap stays flat even for 30k–100k+ row exports.
 */
class MigrationStagingStore(
    internal val db: ActualDatabase,
) {
    fun initSchema() {
        db.transaction {
            db.dropHelperTables()
            db.execute("DROP TABLE IF EXISTS migration_staging")
            db.execute(
                "CREATE TABLE migration_staging (" +
                    "seq INTEGER PRIMARY KEY AUTOINCREMENT, " +
                    "source TEXT NOT NULL, " +
                    "account_name TEXT NOT NULL, " +
                    "date_iso TEXT NOT NULL, " +
                    "amount_minor INTEGER NOT NULL, " +
                    "payee_name TEXT, " +
                    "imported_payee TEXT, " +
                    "category_name TEXT, " +
                    "notes TEXT, " +
                    "imported_id TEXT NOT NULL, " +
                    "cleared INTEGER NOT NULL DEFAULT 1, " +
                    "income INTEGER NOT NULL, " +
                    "opening_balance INTEGER NOT NULL, " +
                    "transfer_account TEXT, " +
                    "transfer_key TEXT, " +
                    "off_budget INTEGER NOT NULL, " +
                    "transaction_id TEXT, " +
                    "mate_seq INTEGER)",
            )
            createIndexes()
        }
    }

    /** Streams every row from [reader] directly into SQLite in bounded write transactions. */
    fun stageCsv(
        reader: StreamingCsvReader,
        source: MigrationSource? = null,
        maxWarnings: Int = 50,
        expectedCurrency: String? = null,
        dateOrder: MigrationDateOrder = MigrationDateOrder.AUTO,
    ): MigrationSummary {
        val headers = reader.readRow() ?: error("Empty CSV file")
        val resolved = source ?: detectAnyMigrationSource(headers) ?: error("Unrecognized CSV format")
        val parseRow = rowParserFor(resolved, headers, expectedCurrency, dateOrder)
        requireMigrationColumns(headers, resolved)
        initSchema()
        val counters = StageCounters(maxWarnings)
        var succeeded = false
        try {
            reader.forEachRow { cells -> processCsvRow(cells, parseRow, counters) }
            if (counters.pending.isNotEmpty()) flush(counters.pending)
            succeeded = true
        } finally {
            if (!succeeded) runCatching { db.execute("DELETE FROM migration_staging") }
        }
        return summarize(resolved, counters.staged, counters.skipped, counters.warnings)
    }

    private fun processCsvRow(
        cells: List<String>,
        parseRow: (List<String>) -> RowParseResult,
        counters: StageCounters,
    ) {
        counters.rowNumber++
        when (val result = parseRow(cells)) {
            is RowParseResult.Ok -> {
                val rows = listOfNotNull(result.row, result.counterpart)
                counters.pending += rows
                counters.staged += rows.size
                result.counterpartSkipped?.let { counters.skip(it) }
                if (counters.pending.size >= MIGRATION_BATCH_SIZE) flush(counters.pending)
            }

            is RowParseResult.Skip -> {
                counters.skip(result.reason)
            }
        }
    }

    private class StageCounters(
        val maxWarnings: Int,
    ) {
        var rowNumber = 1
        var staged = 0
        var skipped = 0
        val warnings = mutableListOf<MigrationWarning>()
        val pending = mutableListOf<StagedTransaction>()

        fun skip(reason: String) {
            skipped++
            if (warnings.size < maxWarnings) warnings += MigrationWarning(rowNumber, reason)
        }
    }

    /** Keyset-paginated reader matching `BudgetSnapshotDao.findPage` (`LIMIT 500`). */
    fun readPage(
        afterSeq: Long,
        pageSize: Int = MIGRATION_BATCH_SIZE,
    ): List<StagedTransaction> {
        require(pageSize > 0) { "pageSize must be positive" }
        return db
            .query("SELECT * FROM migration_staging WHERE seq > ? ORDER BY seq ASC LIMIT ?", afterSeq, pageSize)
            .map(::toStaged)
    }

    /** Iterates every staged row in [pageSize] keyset-paginated slices. */
    fun forEachPage(
        pageSize: Int = MIGRATION_BATCH_SIZE,
        onPage: (List<StagedTransaction>) -> Unit,
    ) {
        var afterSeq = 0L
        while (true) {
            val page = readPage(afterSeq, pageSize)
            if (page.isEmpty()) return
            onPage(page)
            afterSeq = page.last().seq
        }
    }

    internal fun flushRows(rows: MutableList<StagedTransaction>) = flush(rows)

    /** Made before the rows arrive: building an index afterwards would sort the whole file in memory. */
    private fun createIndexes() {
        listOf(
            "account_date" to "account_name, date_iso, amount_minor",
            "id" to "account_name, imported_id",
            "transfer" to "transfer_key, amount_minor",
            "category" to "LOWER(TRIM(category_name))",
        ).forEach { (name, columns) -> db.execute("CREATE INDEX idx_migration_staging_$name ON migration_staging ($columns)") }
    }

    /** Removes every staged row, with the tables that held them. */
    fun dropTables() {
        runCatching {
            db.dropHelperTables()
            db.execute("DROP TABLE IF EXISTS migration_staging")
        }
    }

    private fun flush(rows: MutableList<StagedTransaction>) {
        db.transaction {
            rows.forEach { row ->
                db.execute(
                    "INSERT INTO migration_staging " +
                        "(source, account_name, date_iso, amount_minor, payee_name, " +
                        "imported_payee, category_name, notes, imported_id, cleared, " +
                        "income, opening_balance, transfer_account, transfer_key, off_budget) " +
                        "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                    row.source.name,
                    row.accountName,
                    row.dateIso,
                    row.amountMinor,
                    row.payeeName,
                    row.importedPayee,
                    row.categoryName,
                    row.notes,
                    row.importedId,
                    if (row.cleared) 1 else 0,
                    if (row.income) 1 else 0,
                    if (row.openingBalance) 1 else 0,
                    row.transferAccount,
                    row.transferKey,
                    if (row.offBudgetAccount) 1 else 0,
                )
            }
        }
        rows.clear()
    }

    private fun summarize(
        source: MigrationSource,
        staged: Int,
        skipped: Int,
        warnings: List<MigrationWarning>,
    ): MigrationSummary {
        val accounts =
            db
                .query("SELECT DISTINCT account_name FROM migration_staging ORDER BY account_name ASC LIMIT ?", MIGRATION_BATCH_SIZE)
                .map { it["account_name"] as String }
        val categories =
            db
                .query(
                    "SELECT DISTINCT category_name FROM migration_staging WHERE category_name IS NOT NULL ORDER BY category_name ASC LIMIT ?",
                    MIGRATION_BATCH_SIZE,
                ).map { it["category_name"] as String }
        val bounds = db.first("SELECT MIN(date_iso) AS min_d, MAX(date_iso) AS max_d FROM migration_staging")
        return MigrationSummary(
            source = source,
            stagedCount = staged,
            skippedCount = skipped,
            accounts = accounts,
            categories = categories,
            earliestDate = bounds?.get("min_d") as? String,
            latestDate = bounds?.get("max_d") as? String,
            warnings = warnings,
        )
    }

    internal fun toStaged(row: Map<String, Any?>): StagedTransaction =
        StagedTransaction(
            seq = (row["seq"] as Number).toLong(),
            source = MigrationSource.valueOf(row["source"] as String),
            accountName = row["account_name"] as String,
            dateIso = row["date_iso"] as String,
            amountMinor = (row["amount_minor"] as Number).toLong(),
            payeeName = row["payee_name"] as? String,
            importedPayee = row["imported_payee"] as? String,
            categoryName = row["category_name"] as? String,
            notes = row["notes"] as? String,
            importedId = row["imported_id"] as String,
            cleared = (row["cleared"] as Number).toLong() != 0L,
            income = (row["income"] as Number).toLong() != 0L,
            openingBalance = (row["opening_balance"] as Number).toLong() != 0L,
            offBudgetAccount = (row["off_budget"] as Number).toLong() != 0L,
            transferAccount = row["transfer_account"] as? String,
            transferKey = row["transfer_key"] as? String,
            transactionId = row["transaction_id"] as? String,
            mateSeq = (row["mate_seq"] as? Number)?.toLong(),
        )
}

private fun rowParserFor(
    source: MigrationSource,
    headers: List<String>,
    expectedCurrency: String?,
    dateOrder: MigrationDateOrder,
): (List<String>) -> RowParseResult =
    when (source) {
        MigrationSource.MINT -> MintCsvAdapter(headers, dateOrder)::parse
        MigrationSource.MONARCH -> MonarchCsvAdapter(headers, dateOrder)::parse
        MigrationSource.YNAB -> YnabRegisterCsvAdapter(headers, dateOrder)::parse
        MigrationSource.YNAB4 -> throw UnsupportedOperationException("Use Ynab4Importer for .ynab4 archives")
        MigrationSource.SIMPLIFI -> SimplifiCsvAdapter(headers, dateOrder)::parse
        MigrationSource.FIREFLY -> FireflyCsvAdapter(headers, expectedCurrency, dateOrder)::parse
    }

private fun ActualDatabase.dropHelperTables() {
    listOf("income", "repeats", "sides", "claimed").forEach { execute("DROP TABLE IF EXISTS migration_staging_$it") }
}
