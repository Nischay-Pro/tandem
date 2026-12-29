package app.tandemforactual.data.migration

/** Supported whole-budget migration sources. */
enum class MigrationSource {
    MINT,
    MONARCH,
    YNAB,
    YNAB4,
    SIMPLIFI,
    FIREFLY,
}

/** One normalized row staged in SQLite prior to batched commit. */
data class StagedTransaction(
    val seq: Long = 0,
    val source: MigrationSource,
    val accountName: String,
    val dateIso: String,
    val amountMinor: Long,
    val payeeName: String?,
    val importedPayee: String?,
    val categoryName: String?,
    val notes: String?,
    val importedId: String,
    val cleared: Boolean = true,
    /** Set only from the source's own marking, never from the amount's sign. */
    val income: Boolean = false,
    val openingBalance: Boolean = false,
    /** The source says this row's account is outside the budget. */
    val offBudgetAccount: Boolean = false,
    /** The account on the other side of a transfer, and a key both sides share. */
    val transferAccount: String? = null,
    val transferKey: String? = null,
    /** The id this row is written under, and the staged row it's linked to; both set by `prepareCommit`. */
    val transactionId: String? = null,
    val mateSeq: Long? = null,
)

/** Non-fatal warning collected while staging a migration file. */
data class MigrationWarning(
    val rowNumber: Int,
    val reason: String,
)

/** Summary returned after streaming a migration file into the staging table. */
data class MigrationSummary(
    val source: MigrationSource,
    val stagedCount: Int,
    val skippedCount: Int,
    val accounts: List<String>,
    val categories: List<String>,
    val earliestDate: String?,
    val latestDate: String?,
    val warnings: List<MigrationWarning>,
)

/** Matches Tandem's `SNAPSHOT_LOCAL_BATCH_SIZE` so large (>30k) imports stay memory-flat. */
const val MIGRATION_BATCH_SIZE = 500

/** Actual's `TransactionSchema.conformed` rejects dates before 1995-01-01. */
const val MIN_ACTUAL_DATE = "1995-01-01"
