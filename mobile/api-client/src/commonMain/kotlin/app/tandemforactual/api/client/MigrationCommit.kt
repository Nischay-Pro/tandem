package app.tandemforactual.api.client

import app.tandemforactual.data.migration.MIGRATION_BATCH_SIZE
import app.tandemforactual.data.migration.MigrationDateOrder
import app.tandemforactual.data.migration.MigrationSource
import app.tandemforactual.data.migration.MigrationStagingStore
import app.tandemforactual.data.migration.StreamingCsvReader
import app.tandemforactual.data.migration.Ynab4ImportSummary
import app.tandemforactual.data.migration.Ynab4Importer
import app.tandemforactual.data.migration.prepareCommit
import app.tandemforactual.data.migration.requireMigrationColumns
import app.tandemforactual.data.migration.stagedAccountNames
import app.tandemforactual.data.migration.streamingCsvReaderOf
import app.tandemforactual.data.migration.trackingAccounts
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlinx.io.buffered
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem
import kotlinx.io.readByteArray
import kotlinx.io.readLine

private const val MAX_BUDGET_NAME_LENGTH = 100
private const val MAX_MIGRATION_ZIP_BYTES = 50L * 1024 * 1024

/** Summary returned after staging and committing a migration file into a budget. */
data class MigrationCommitResult(
    val source: MigrationSource,
    val accountsCreated: Int,
    val categoriesCreated: Int,
    val transactionsImported: Int,
    val skippedCount: Int,
    val budgetId: String? = null,
    val budgetName: String? = null,
    val monthlyAllocationsImported: Int = 0,
    val monthlyAllocationsSkipped: Int = 0,
    val monthlyAllocationsKept: Int = 0,
)

internal data class AllocationCommitStats(
    val imported: Int,
    val skipped: Int,
    val kept: Int = 0,
)

internal data class AccountRef(
    val id: String,
    val offBudget: Boolean,
    val transferPayee: String? = null,
)

internal data class GroupLookup(
    val id: String,
    val isIncome: Boolean,
    val hidden: Boolean,
)

/**
 * Imports [bytes] into a **brand-new** server budget seeded from [emptyDatabase], leaving existing budgets untouched.
 * Uploads via [restoreBudgetAsNew] first and deletes the newly created server budget if staging or commit fails.
 */
suspend fun TandemApiClient.importMigrationAsNewBudget(
    emptyDatabase: ByteArray,
    newBudgetName: String,
    source: MigrationSource,
    bytes: ByteArray,
    runRules: Boolean = false,
    markUnreviewed: Boolean = false,
    expectedCurrency: String? = null,
    dateOrder: MigrationDateOrder = MigrationDateOrder.AUTO,
    onProgress: (Int) -> Unit = {},
): MigrationCommitResult =
    call {
        budgetFiles ?: throw TandemApiException("not_supported")
        val trimmed = newBudgetName.trim()
        if (trimmed.isEmpty() || trimmed.length > MAX_BUDGET_NAME_LENGTH) {
            throw TandemApiException("invalid_budget_name")
        }
        requireMigrationFile(source, bytes)
        val restored = restoreBudgetAsNew(emptyDatabase, null, trimmed, null)
        var succeeded = false
        try {
            val result =
                importMigrationToBudget(
                    budgetId = restored.budgetId,
                    encryptionPassword = null,
                    source = source,
                    bytes = bytes,
                    runRules = runRules,
                    markUnreviewed = markUnreviewed,
                    expectedCurrency = expectedCurrency,
                    dateOrder = dateOrder,
                    onProgress = onProgress,
                )
            succeeded = true
            result.copy(budgetId = restored.budgetId, budgetName = restored.name)
        } finally {
            if (!succeeded) {
                withContext(NonCancellable) {
                    runCatching { deleteBudgetFromServer(restored.budgetId) }
                }
            }
        }
    }

/**
 * Streams [bytes] (either a CSV export or a YNAB4 `.ynab4` zip archive) into a sealed scratch SQLite
 * [MigrationStagingStore], then commits staged rows into [budgetId] in [MIGRATION_BATCH_SIZE] (500-row) pages.
 * Always writes with `runTransfers = false` so paired transfer legs are never double-counted.
 */
suspend fun TandemApiClient.importMigrationToBudget(
    budgetId: String,
    encryptionPassword: String?,
    source: MigrationSource,
    bytes: ByteArray,
    runRules: Boolean = false,
    markUnreviewed: Boolean = false,
    expectedCurrency: String? = null,
    dateOrder: MigrationDateOrder = MigrationDateOrder.AUTO,
    onProgress: (Int) -> Unit = {},
): MigrationCommitResult =
    call {
        budgetFiles ?: throw TandemApiException("not_supported")
        val target = budget(budgetId, encryptionPassword)
        val staging = MigrationStagingStore(target.db)
        try {
            var ynab4: Ynab4ImportSummary? = null
            val skipped =
                if (source == MigrationSource.YNAB4) {
                    Ynab4Importer.stageZipArchive(bytes, staging).also { ynab4 = it }.skippedCount
                } else {
                    staging
                        .stageCsv(
                            reader = streamingCsvReaderOf(bytes.decodeToString()),
                            source = source,
                            expectedCurrency = expectedCurrency,
                            dateOrder = dateOrder,
                        ).skippedCount
                }
            val committed =
                commitStagedPages(target, today(), staging, runRules, markUnreviewed, ynab4, onProgress)
            committed.copy(source = source, skippedCount = skipped + committed.skippedCount, budgetId = budgetId)
        } finally {
            staging.dropTables()
        }
    }

/**
 * Streams a migration file at [filePath] into [budgetId] without buffering CSV exports in memory.
 * For YNAB4 zip archives, reads bounded zip bytes up to [maxZipBytes] before extracting `Budget.yfull`.
 */
suspend fun TandemApiClient.importMigrationFileToBudget(
    budgetId: String,
    encryptionPassword: String?,
    source: MigrationSource,
    filePath: String,
    runRules: Boolean = false,
    markUnreviewed: Boolean = false,
    expectedCurrency: String? = null,
    maxZipBytes: Long = MAX_MIGRATION_ZIP_BYTES,
    dateOrder: MigrationDateOrder = MigrationDateOrder.AUTO,
    onProgress: (Int) -> Unit = {},
): MigrationCommitResult =
    call {
        budgetFiles ?: throw TandemApiException("not_supported")
        val target = budget(budgetId, encryptionPassword)
        val staging = MigrationStagingStore(target.db)
        try {
            val path = Path(filePath)
            val size = SystemFileSystem.metadataOrNull(path)?.size ?: throw TandemApiException("file_unavailable")
            if (source == MigrationSource.YNAB4) {
                if (size > maxZipBytes) throw TandemApiException("archive_too_large")
                val bytes = SystemFileSystem.source(path).buffered().use { it.readByteArray() }
                val y4 = Ynab4Importer.stageZipArchive(bytes, staging)
                val committed = commitStagedPages(target, today(), staging, runRules, markUnreviewed, y4, onProgress)
                committed.copy(source = source, skippedCount = y4.skippedCount + committed.skippedCount, budgetId = budgetId)
            } else {
                val skipped =
                    SystemFileSystem.source(path).buffered().use { buffered ->
                        val reader = StreamingCsvReader(nextLine = { buffered.readLine() })
                        staging
                            .stageCsv(
                                reader = reader,
                                source = source,
                                expectedCurrency = expectedCurrency,
                                dateOrder = dateOrder,
                            ).skippedCount
                    }
                val committed = commitStagedPages(target, today(), staging, runRules, markUnreviewed, null, onProgress)
                committed.copy(source = source, skippedCount = skipped + committed.skippedCount, budgetId = budgetId)
            }
        } finally {
            staging.dropTables()
        }
    }

/** Imports a migration file at [filePath] into a brand-new server budget seeded from [emptyDatabase]. */
suspend fun TandemApiClient.importMigrationFileAsNewBudget(
    emptyDatabase: ByteArray,
    newBudgetName: String,
    source: MigrationSource,
    filePath: String,
    runRules: Boolean = false,
    markUnreviewed: Boolean = false,
    expectedCurrency: String? = null,
    dateOrder: MigrationDateOrder = MigrationDateOrder.AUTO,
    onProgress: (Int) -> Unit = {},
): MigrationCommitResult =
    call {
        budgetFiles ?: throw TandemApiException("not_supported")
        val trimmed = newBudgetName.trim()
        if (trimmed.isEmpty() || trimmed.length > MAX_BUDGET_NAME_LENGTH) {
            throw TandemApiException("invalid_budget_name")
        }
        requireMigrationFile(source, filePath)
        val restored = restoreBudgetAsNew(emptyDatabase, null, trimmed, null)
        var succeeded = false
        try {
            val result =
                importMigrationFileToBudget(
                    budgetId = restored.budgetId,
                    encryptionPassword = null,
                    source = source,
                    filePath = filePath,
                    runRules = runRules,
                    markUnreviewed = markUnreviewed,
                    expectedCurrency = expectedCurrency,
                    dateOrder = dateOrder,
                    onProgress = onProgress,
                )
            succeeded = true
            result.copy(budgetId = restored.budgetId, budgetName = restored.name)
        } finally {
            if (!succeeded) {
                withContext(NonCancellable) {
                    runCatching { deleteBudgetFromServer(restored.budgetId) }
                }
            }
        }
    }

private fun requireMigrationFile(
    source: MigrationSource,
    bytes: ByteArray,
) {
    if (source == MigrationSource.YNAB4) {
        Ynab4Importer.requireZipArchive(bytes)
    } else {
        requireMigrationColumns(streamingCsvReaderOf(bytes.decodeToString()).readRow().orEmpty(), source)
    }
}

private fun requireMigrationFile(
    source: MigrationSource,
    filePath: String,
) {
    val path = Path(filePath)
    val size = SystemFileSystem.metadataOrNull(path)?.size ?: throw TandemApiException("file_unavailable")
    SystemFileSystem.source(path).buffered().use { buffered ->
        if (source == MigrationSource.YNAB4) {
            if (size > MAX_MIGRATION_ZIP_BYTES) throw TandemApiException("archive_too_large")
            Ynab4Importer.requireZipArchive(buffered.readByteArray())
        } else {
            requireMigrationColumns(StreamingCsvReader(nextLine = { buffered.readLine() }).readRow().orEmpty(), source)
        }
    }
}

private suspend fun commitStagedPages(
    target: ActualDirectBudget,
    todayIso: String,
    staging: MigrationStagingStore,
    runRules: Boolean,
    markUnreviewed: Boolean,
    ynab4: Ynab4ImportSummary?,
    onProgress: (Int) -> Unit,
): MigrationCommitResult {
    staging.prepareCommit()
    val rows = MigrationRowCommit(target, todayIso, staging, runRules, markUnreviewed)
    val accounts = ynab4?.accounts.orEmpty()
    val offBudget = ynab4?.let { accounts.filterNot { it.onBudget }.map { it.name }.toSet() } ?: staging.trackingAccounts()
    // Accounts of one name become one, which stays open if any of them is.
    val open = accounts.filterNot { it.hidden }.map { accountKey(it.name) }.toSet()
    val closed = accounts.map { it.name }.filterNot { accountKey(it) in open }.toSet()
    rows.createAccounts(staging.stagedAccountNames(), offBudget, closed)
    var imported = 0
    var afterSeq = 0L
    while (true) {
        val page = staging.readPage(afterSeq, MIGRATION_BATCH_SIZE)
        if (page.isEmpty()) break
        imported += rows.commitPage(page)
        onProgress(imported)
        afterSeq = page.last().seq
    }
    val allocations = ynab4?.let { rows.commitYnab4Budgets(it) } ?: AllocationCommitStats(0, 0)
    // A later edit would notice a budget replaced on the server; nothing follows the last one.
    target.syncWhenPossible(failIfReplaced = true)
    return MigrationCommitResult(
        source = MigrationSource.MINT,
        accountsCreated = rows.accountsCreated,
        categoriesCreated = rows.categoriesCreated,
        transactionsImported = imported,
        skippedCount = rows.skippedDuplicates,
        monthlyAllocationsImported = allocations.imported,
        monthlyAllocationsSkipped = allocations.skipped,
        monthlyAllocationsKept = allocations.kept,
    )
}
