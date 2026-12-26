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
import app.tandemforactual.data.migration.Ynab4Importer
import app.tandemforactual.data.migration.Ynab4MonthlyAllocation
import app.tandemforactual.data.migration.streamingCsvReaderOf
import kotlin.uuid.Uuid
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

private const val MAX_BUDGET_NAME_LENGTH = 100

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
            result.copy(budgetId = restored.budgetId, budgetName = restored.name)
        } catch (t: Throwable) {
            withContext(NonCancellable) {
                runCatching { deleteBudgetFromServer(restored.budgetId) }
            }
            throw t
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
        val files = budgetFiles ?: throw TandemApiException("not_supported")
        val scratch = "migrate-${newId()}"
        try {
            val db =
                if (files.canSeal) {
                    files.installSealed(scratch, ByteArray(0), Uuid.random().toByteArray() + Uuid.random().toByteArray(), "{}")
                } else {
                    files.install(scratch, ByteArray(0))
                }
            try {
                val staging = MigrationStagingStore(db)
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
                val target = budget(budgetId, encryptionPassword)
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
                db.close()
            }
        } finally {
            files.remove(scratch)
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

    var afterSeq = 0L
    while (true) {
        val page = staging.readPage(afterSeq, MIGRATION_BATCH_SIZE)
        if (page.isEmpty()) break
        target.edit(todayIso) { edits ->
            val tx = ActualTransactions(target.writer)
            val byAccount = page.groupBy(StagedTransaction::accountName)
            byAccount.forEach { (accountName, rows) ->
                val accountId =
                    accountIds.getOrPut(accountName.trim().lowercase()) {
                        accountsCreated++
                        edits.createAccount(accountName, offBudget = false, accountGroupId = null, balance = 0L)
                    }
                val txMaps =
                    rows.map { row ->
                        val catId =
                            row.categoryName?.let { rawCat ->
                                ensureCategory(edits, rawCat, categoryIds, groups) { categoriesCreated++ }
                            }
                        val notes =
                            if (markUnreviewed) {
                                listOfNotNull(row.notes?.takeIf { it.isNotBlank() }, "#unreviewed").joinToString(" ")
                            } else {
                                row.notes
                            }
                        linkedMapOf<String, Any?>(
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
                tx.addTransactions(
                    accountId = accountId,
                    transactions = txMaps,
                    runTransfers = false,
                    keepCategory = true,
                    runRules = runRules,
                )
                imported += rows.size
                onProgress(imported)
            }
        }
        afterSeq = page.last().seq
    }
    var allocationsImported = 0
    if (ynab4Allocations.isNotEmpty()) {
        ynab4Allocations.chunked(MIGRATION_BATCH_SIZE).forEach { chunk ->
            target.edit(todayIso) { edits ->
                chunk.forEach { alloc ->
                    if (alloc.budgetedMinor == 0L && !alloc.carryover) return@forEach
                    val rawCat = ynab4CategoryNames[alloc.categoryId] ?: return@forEach
                    val catId = ensureCategory(edits, rawCat, categoryIds, groups) { categoriesCreated++ }
                    try {
                        if (alloc.budgetedMinor != 0L) {
                            edits.setBudgetAmount(categoryId = catId, month = alloc.month, amount = alloc.budgetedMinor)
                        }
                        if (alloc.carryover) {
                            edits.setBudgetCarryover(categoryId = catId, month = alloc.month, enabled = true)
                        }
                        allocationsImported++
                    } catch (_: ActualEditException) {
                        // Skip historical months outside Actual's createdMonths window instead of aborting post-commit.
                    }
                }
            }
        }
    }
    return MigrationCommitResult(
        source = MigrationSource.MINT,
        accountsCreated = accountsCreated,
        categoriesCreated = categoriesCreated,
        transactionsImported = imported,
        skippedCount = 0,
        monthlyAllocationsImported = allocationsImported,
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
