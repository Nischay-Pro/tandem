package app.tandemforactual.data.migration

/** A random UUID, in SQL so that giving every staged row one holds nothing in memory. */
private const val RANDOM_UUID =
    "lower(hex(randomblob(4)) || '-' || hex(randomblob(2)) || '-4' || substr(hex(randomblob(2)), 2) || '-' || " +
        "substr('89ab', 1 + (random() & 3), 1) || substr(hex(randomblob(2)), 2) || '-' || hex(randomblob(6)))"

/**
 * Settles everything that takes the whole file, inside the staging table: which Firefly categories are income, ids for
 * repeated rows, the id each row is written under, and which two rows are the sides of one transfer. Only sides in
 * different accounts whose amounts cancel are linked, the nth outgoing with the nth incoming.
 */
fun MigrationStagingStore.prepareCommit() {
    db.transaction {
        db.execute("CREATE TABLE IF NOT EXISTS migration_staging_claimed (id TEXT PRIMARY KEY)")
        settleFireflyIncome()
        numberRepeatedIds()
        db.execute("UPDATE migration_staging SET transaction_id = $RANDOM_UUID")
        pairTransfers()
    }
}

/**
 * A category is income only if, over the file, its deposits outweigh what was withdrawn in it; else they are refunds.
 * Withdrawals that pay off a liability count too.
 */
private fun MigrationStagingStore.settleFireflyIncome() {
    val name = "LOWER(TRIM(category_name))"
    db.execute("CREATE TABLE migration_staging_income (name TEXT PRIMARY KEY) WITHOUT ROWID")
    db.execute(
        "INSERT INTO migration_staging_income SELECT $name FROM migration_staging " +
            "WHERE source = 'FIREFLY' AND category_name IS NOT NULL AND opening_balance = 0 AND (transfer_account IS NULL " +
            "OR (amount_minor < 0 AND transfer_account IN (SELECT account_name FROM migration_staging WHERE off_budget = 1))) " +
            "GROUP BY $name HAVING SUM(income) > 0 AND SUM(amount_minor) > 0",
    )
    db.execute(
        "UPDATE migration_staging SET income = " +
            "(transfer_account IS NULL AND $name IN (SELECT name FROM migration_staging_income)) " +
            "WHERE source = 'FIREFLY' AND category_name IS NOT NULL",
    )
    db.execute("DROP TABLE migration_staging_income")
}

/** Keeps rows an export gave one reference apart, the same way every time the file is read. */
private fun MigrationStagingStore.numberRepeatedIds() {
    db.execute("CREATE TABLE migration_staging_repeats (seq INTEGER PRIMARY KEY, n INTEGER NOT NULL)")
    db.execute(
        "INSERT INTO migration_staging_repeats SELECT seq, n FROM (SELECT seq, " +
            "ROW_NUMBER() OVER (PARTITION BY account_name, imported_id ORDER BY seq) AS n FROM migration_staging) " +
            "WHERE n > 1",
    )
    db.execute(
        "UPDATE migration_staging SET imported_id = imported_id || '#' || " +
            "(SELECT n FROM migration_staging_repeats r WHERE r.seq = migration_staging.seq) " +
            "WHERE seq IN (SELECT seq FROM migration_staging_repeats)",
    )
    db.execute("DROP TABLE migration_staging_repeats")
}

private fun MigrationStagingStore.pairTransfers() {
    db.execute(
        "CREATE TABLE migration_staging_sides (seq INTEGER PRIMARY KEY, transfer_key TEXT NOT NULL, " +
            "amount_minor INTEGER NOT NULL, account TEXT NOT NULL, n INTEGER NOT NULL)",
    )
    db.execute("CREATE INDEX idx_migration_staging_sides ON migration_staging_sides (transfer_key, amount_minor, n)")
    db.execute(
        "INSERT INTO migration_staging_sides SELECT seq, transfer_key, amount_minor, LOWER(account_name), " +
            "ROW_NUMBER() OVER (PARTITION BY transfer_key, amount_minor ORDER BY seq) " +
            "FROM migration_staging WHERE transfer_key IS NOT NULL",
    )
    db.execute(
        "UPDATE migration_staging SET mate_seq = (SELECT other.seq FROM migration_staging_sides mine " +
            "JOIN migration_staging_sides other ON other.transfer_key = mine.transfer_key " +
            "AND other.amount_minor = -mine.amount_minor AND other.n = mine.n " +
            "AND other.seq <> mine.seq AND other.account <> mine.account " +
            "WHERE mine.seq = migration_staging.seq) WHERE transfer_key IS NOT NULL",
    )
    db.execute("DROP TABLE migration_staging_sides")
}

/** The staged row numbered [seq]. */
fun MigrationStagingStore.stagedRow(seq: Long): StagedTransaction =
    toStaged(db.query("SELECT * FROM migration_staging WHERE seq = ?", seq).single())

/** Every account the staged rows name, in the order the file first names them. */
fun MigrationStagingStore.stagedAccountNames(): List<String> =
    db
        .query("SELECT account_name FROM migration_staging GROUP BY account_name ORDER BY MIN(seq)")
        .map { it["account_name"] as String }

/**
 * The accounts the source puts outside the budget: those it says are, and, as YNAB lets a transfer carry a category
 * only when it leaves the budget, the other side of such a YNAB register row. Needs [prepareCommit].
 */
fun MigrationStagingStore.trackingAccounts(): Set<String> =
    db
        .query(
            "SELECT account_name FROM migration_staging WHERE off_budget = 1 UNION " +
                "SELECT other.account_name FROM migration_staging mine " +
                "JOIN migration_staging other ON other.seq = mine.mate_seq " +
                "WHERE mine.source = ? AND mine.category_name IS NOT NULL AND other.category_name IS NULL",
            MigrationSource.YNAB.name,
        ).map { it["account_name"] as String }
        .toSet()
