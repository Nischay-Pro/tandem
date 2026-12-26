package app.tandemforactual.api.client

import app.tandemforactual.data.actual.ActualBudgetEdits
import app.tandemforactual.data.actual.ActualEditException
import app.tandemforactual.data.actual.ActualTransactions
import app.tandemforactual.data.actual.createAccount
import app.tandemforactual.data.actual.createCategory
import app.tandemforactual.data.actual.createCategoryGroup
import app.tandemforactual.data.actual.setBudgetAmount
import app.tandemforactual.data.actual.setBudgetCarryover
import app.tandemforactual.data.migration.MIGRATION_BATCH_SIZE
import app.tandemforactual.data.migration.MigrationSource
import app.tandemforactual.data.migration.MigrationStagingStore
import app.tandemforactual.data.migration.StagedTransaction
import app.tandemforactual.data.migration.StreamingCsvReader
import app.tandemforactual.data.migration.Ynab4Importer
import app.tandemforactual.data.migration.Ynab4MonthlyAllocation
import app.tandemforactual.data.migration.streamingCsvReaderOf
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
)

private data class GroupLookup(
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
    onProgress: (Int) -> Unit = {},
): MigrationCommitResult =
    call {
        budgetFiles ?: throw TandemApiException("not_supported")
        val trimmed = newBudgetName.trim()
        if (trimmed.isEmpty() || trimmed.length > MAX_BUDGET_NAME_LENGTH) {
            throw TandemApiException("invalid_budget_name")
        }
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
    onProgress: (Int) -> Unit = {},
): MigrationCommitResult =
    call {
        budgetFiles ?: throw TandemApiException("not_supported")
        val target = budget(budgetId, encryptionPassword)
        val staging = MigrationStagingStore(target.db)
        try {
            var ynab4Allocations: List<Ynab4MonthlyAllocation> = emptyList()
            var ynab4CategoryNames: Map<String, String> = emptyMap()
            val skipped =
                if (source == MigrationSource.YNAB4) {
                    val y4 = Ynab4Importer.stageZipArchive(bytes, staging)
                    ynab4Allocations = y4.allocations
                    ynab4CategoryNames = y4.categories.associate { it.entityId to "${it.groupName}: ${it.name}" }
                    y4.skippedCount
                } else {
                    staging
                        .stageCsv(
                            reader = streamingCsvReaderOf(bytes.decodeToString()),
                            source = source,
                            expectedCurrency = expectedCurrency,
                        ).skippedCount
                }
            val committed =
                commitStagedPages(
                    target = target,
                    todayIso = today(),
                    staging = staging,
                    runRules = runRules,
                    markUnreviewed = markUnreviewed,
                    ynab4Allocations = ynab4Allocations,
                    ynab4CategoryNames = ynab4CategoryNames,
                    onProgress = onProgress,
                )
            committed.copy(source = source, skippedCount = skipped, budgetId = budgetId)
        } finally {
            staging.clearRows()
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
    onProgress: (Int) -> Unit = {},
): MigrationCommitResult =
    call {
        budgetFiles ?: throw TandemApiException("not_supported")
        val target = budget(budgetId, encryptionPassword)
        val staging = MigrationStagingStore(target.db)
        try {
            val path = Path(filePath)
            val size = SystemFileSystem.metadataOrNull(path)?.size ?: throw IllegalArgumentException("Migration file is unavailable")
            if (source == MigrationSource.YNAB4) {
                require(size <= maxZipBytes) { "Migration archive exceeds $maxZipBytes bytes" }
                val bytes = SystemFileSystem.source(path).buffered().use { it.readByteArray() }
                val y4 = Ynab4Importer.stageZipArchive(bytes, staging)
                val catNames = y4.categories.associate { it.entityId to "${it.groupName}: ${it.name}" }
                val committed =
                    commitStagedPages(target, today(), staging, runRules, markUnreviewed, y4.allocations, catNames, onProgress)
                committed.copy(source = source, skippedCount = y4.skippedCount, budgetId = budgetId)
            } else {
                val skipped =
                    SystemFileSystem.source(path).buffered().use { buffered ->
                        val reader = StreamingCsvReader(nextLine = { buffered.readLine() })
                        staging.stageCsv(reader = reader, source = source, expectedCurrency = expectedCurrency).skippedCount
                    }
                val committed =
                    commitStagedPages(target, today(), staging, runRules, markUnreviewed, emptyList(), emptyMap(), onProgress)
                committed.copy(source = source, skippedCount = skipped, budgetId = budgetId)
            }
        } finally {
            staging.clearRows()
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
    onProgress: (Int) -> Unit = {},
): MigrationCommitResult =
    call {
        budgetFiles ?: throw TandemApiException("not_supported")
        val trimmed = newBudgetName.trim()
        if (trimmed.isEmpty() || trimmed.length > MAX_BUDGET_NAME_LENGTH) {
            throw TandemApiException("invalid_budget_name")
        }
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

private suspend fun commitStagedPages(
    target: ActualDirectBudget,
    todayIso: String,
    staging: MigrationStagingStore,
    runRules: Boolean,
    markUnreviewed: Boolean,
    ynab4Allocations: List<Ynab4MonthlyAllocation>,
    ynab4CategoryNames: Map<String, String>,
    onProgress: (Int) -> Unit,
): MigrationCommitResult {
    var accountsCreated = 0
    var categoriesCreated = 0
    var imported = 0
    val accountIds = mutableMapOf<String, String>()
    val categoryIds = mutableMapOf<String, String>()
    val groups = mutableMapOf<String, GroupLookup>()

    loadExistingLookups(target, accountIds, categoryIds, groups)

    val context = MigrationLookups(accountIds, categoryIds, groups)
    var afterSeq = 0L
    while (true) {
        val page = staging.readPage(afterSeq, MIGRATION_BATCH_SIZE)
        if (page.isEmpty()) break
        val pageCount =
            commitOnePage(target, todayIso, page, context, runRules, markUnreviewed) {
                imported += it
                onProgress(imported)
            }
        accountsCreated += pageCount.first
        categoriesCreated += pageCount.second
        afterSeq = page.last().seq
    }
    val allocResult =
        commitYnab4Allocations(target, todayIso, ynab4Allocations, ynab4CategoryNames, categoryIds, groups)
    categoriesCreated += allocResult.categoriesCreated
    return MigrationCommitResult(
        source = MigrationSource.MINT,
        accountsCreated = accountsCreated,
        categoriesCreated = categoriesCreated,
        transactionsImported = imported,
        skippedCount = 0,
        monthlyAllocationsImported = allocResult.imported,
        monthlyAllocationsSkipped = allocResult.skipped,
    )
}

private fun loadExistingLookups(
    target: ActualDirectBudget,
    accountIds: MutableMap<String, String>,
    categoryIds: MutableMap<String, String>,
    groups: MutableMap<String, GroupLookup>,
) {
    target.db.query("SELECT id, name FROM accounts WHERE tombstone = 0").forEach { row ->
        accountIds[(row["name"] as String).trim().lowercase()] = row["id"] as String
    }
    target.db.query("SELECT id, name, is_income, hidden FROM category_groups WHERE tombstone = 0").forEach { row ->
        groups[(row["name"] as String).trim().lowercase()] =
            GroupLookup(
                id = row["id"] as String,
                isIncome = ((row["is_income"] as? Number)?.toLong() ?: 0L) != 0L,
                hidden = ((row["hidden"] as? Number)?.toLong() ?: 0L) != 0L,
            )
    }
    target.db.query("SELECT id, name, cat_group FROM categories WHERE tombstone = 0").forEach { row ->
        val groupId = row["cat_group"] as? String ?: return@forEach
        val key = categoryKey(groupId, row["name"] as String)
        categoryIds[key] = row["id"] as String
    }
}

private fun categoryKey(
    groupId: String,
    name: String,
): String = "$groupId\u0000${name.trim().lowercase()}"

private fun ensureCategory(
    edits: ActualBudgetEdits,
    rawName: String,
    categoryIds: MutableMap<String, String>,
    groups: MutableMap<String, GroupLookup>,
    onCreated: () -> Unit,
): String {
    val parts = rawName.split(':', limit = 2).map { it.trim() }
    val baseGroupName = if (parts.size == 2 && parts[0].isNotEmpty()) parts[0] else "Imported"
    val catName = (if (parts.size == 2) parts[1].ifEmpty { parts[0] } else parts[0]).ifEmpty { "Uncategorized" }
    val existingGroup = groups[baseGroupName.lowercase()]
    val resolvedGroupName =
        when {
            existingGroup == null -> baseGroupName
            existingGroup.isIncome || existingGroup.hidden -> "$baseGroupName (Imported)"
            else -> baseGroupName
        }
    val group =
        groups.getOrPut(resolvedGroupName.lowercase()) {
            GroupLookup(edits.createCategoryGroup(resolvedGroupName, isIncome = false), isIncome = false, hidden = false)
        }
    val key = categoryKey(group.id, catName)
    categoryIds[key]?.let { return it }
    return edits.createCategory(groupId = group.id, name = catName).also {
        categoryIds[key] = it
        onCreated()
    }
}

private data class MigrationLookups(
    val accountIds: MutableMap<String, String>,
    val categoryIds: MutableMap<String, String>,
    val groups: MutableMap<String, GroupLookup>,
)

private suspend fun commitOnePage(
    target: ActualDirectBudget,
    todayIso: String,
    page: List<StagedTransaction>,
    lookups: MigrationLookups,
    runRules: Boolean,
    markUnreviewed: Boolean,
    onRowsImported: (Int) -> Unit,
): Pair<Int, Int> {
    var accountsCreated = 0
    var categoriesCreated = 0
    var rowCount = 0
    target.edit(todayIso, once = null) { edits ->
        val tx = ActualTransactions(target.writer)
        page.groupBy(StagedTransaction::accountName).forEach { (accountName, rows) ->
            val accountId =
                lookups.accountIds.getOrPut(accountName.trim().lowercase()) {
                    accountsCreated++
                    edits.createAccount(accountName, offBudget = false, accountGroupId = null, balance = 0L)
                }
            val txMaps =
                rows.map { row ->
                    val catId =
                        row.categoryName?.let { rawCat ->
                            ensureCategory(edits, rawCat, lookups.categoryIds, lookups.groups) { categoriesCreated++ }
                        }
                    toTransactionMap(row, catId, markUnreviewed)
                }
            tx.addTransactions(accountId, txMaps, runTransfers = false, keepCategory = true, runRules = runRules)
            rowCount += rows.size
        }
    }
    onRowsImported(rowCount)
    return accountsCreated to categoriesCreated
}

private fun toTransactionMap(
    row: StagedTransaction,
    catId: String?,
    markUnreviewed: Boolean,
): Map<String, Any?> {
    val notes =
        if (markUnreviewed) {
            listOfNotNull(row.notes?.takeIf { it.isNotBlank() }, "#unreviewed").joinToString(" ")
        } else {
            row.notes
        }
    return linkedMapOf(
        "date" to row.dateIso,
        "amount" to row.amountMinor,
        "payee_name" to row.payeeName,
        "imported_payee" to row.importedPayee,
        "category" to catId,
        "notes" to notes,
        "imported_id" to row.importedId,
        "cleared" to row.cleared,
    )
}

private data class AllocationCommitStats(
    val categoriesCreated: Int,
    val imported: Int,
    val skipped: Int,
)

private suspend fun commitYnab4Allocations(
    target: ActualDirectBudget,
    todayIso: String,
    ynab4Allocations: List<Ynab4MonthlyAllocation>,
    ynab4CategoryNames: Map<String, String>,
    categoryIds: MutableMap<String, String>,
    groups: MutableMap<String, GroupLookup>,
): AllocationCommitStats {
    if (ynab4Allocations.isEmpty()) return AllocationCommitStats(0, 0, 0)
    var categoriesCreated = 0
    var allocationsImported = 0
    var allocationsSkipped = 0
    ynab4Allocations.chunked(MIGRATION_BATCH_SIZE).forEach { chunk ->
        target.edit(todayIso, once = null) { edits ->
            chunk.forEach { alloc ->
                val rawCat = ynab4CategoryNames[alloc.categoryId] ?: return@forEach
                if (alloc.budgetedMinor == 0L && !alloc.carryover) return@forEach
                val catId = ensureCategory(edits, rawCat, categoryIds, groups) { categoriesCreated++ }
                try {
                    if (alloc.budgetedMinor != 0L) {
                        edits.setBudgetAmount(categoryId = catId, month = alloc.month, amount = alloc.budgetedMinor)
                    }
                    if (alloc.carryover) edits.setBudgetCarryover(categoryId = catId, month = alloc.month, enabled = true)
                    allocationsImported++
                } catch (_: ActualEditException) {
                    // Historical months outside Actual's createdMonths window are counted in skipped.
                    allocationsSkipped++
                }
            }
        }
    }
    return AllocationCommitStats(categoriesCreated, allocationsImported, allocationsSkipped)
}
