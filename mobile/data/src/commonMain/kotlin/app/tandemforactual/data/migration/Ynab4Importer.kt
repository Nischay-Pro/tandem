package app.tandemforactual.data.migration

import app.tandemforactual.data.actual.ZipArchive
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject

/** Parsed YNAB4 account metadata. */
data class Ynab4Account(
    val entityId: String,
    val name: String,
    val onBudget: Boolean,
    val hidden: Boolean,
)

/** Parsed YNAB4 category group + subcategories. */
data class Ynab4Category(
    val entityId: String,
    val groupName: String,
    val name: String,
    val isIncome: Boolean,
)

/** Parsed YNAB4 monthly budget allocation. */
data class Ynab4MonthlyAllocation(
    val month: String,
    val categoryId: String,
    val budgetedMinor: Long,
    val carryover: Boolean,
)

/** Summary returned by [Ynab4Importer.stageBudgetYfull] or [Ynab4Importer.stageZipArchive]. */
data class Ynab4ImportSummary(
    val accounts: List<Ynab4Account>,
    val categories: List<Ynab4Category>,
    val payees: Map<String, String>,
    val allocations: List<Ynab4MonthlyAllocation>,
    val transactionCount: Int,
    val splitCount: Int,
    val transferCount: Int,
    val skippedCount: Int,
    val warnings: List<MigrationWarning>,
)

private const val MAX_WARNINGS = 50
private val BUILTIN_INCOME_CATEGORIES =
    mapOf(
        "Category/__ImmediateIncome__" to "Income: Available this month",
        "Category/__DeferredIncome__" to "Income: Available next month",
    )

/**
 * First-class YNAB4 (`Budget.yfull` JSON and zipped `.ynab4` folder) importer.
 * Reuses [parseMinorUnits] and [parseMigrationDate] for exact decimal/calendar validation and streams transactions
 * directly into [MigrationStagingStore] in [MIGRATION_BATCH_SIZE] batches.
 */
object Ynab4Importer {
    private val json = Json { ignoreUnknownKeys = true }

    /**
     * Reads a zipped `.ynab4` folder archive, rejects unsafe paths (zip-slip, drive letters, null bytes),
     * reads the shallowest `Budget.ymeta` to locate `relativeDataFolderName`, and stages alive transactions.
     */
    fun stageZipArchive(
        zipBytes: ByteArray,
        staging: MigrationStagingStore,
    ): Ynab4ImportSummary {
        val entries = ZipArchive.read(zipBytes)
        val safeEntries = entries.entries.filter { (name, _) -> isSafeZipPath(name) }
        val ymeta =
            safeEntries
                .filter { (name, _) -> name.endsWith("/Budget.ymeta", ignoreCase = true) || name.equals("Budget.ymeta", ignoreCase = true) }
                .minByOrNull { (name, _) -> name.count { it == '/' || it == '\\' } }
        var ymetaWarning: MigrationWarning? = null
        val dataFolder =
            ymeta?.let { entry ->
                runCatching { json.parseToJsonElement(decodeUtf8NoBom(entry.value)).jsonObject.ynab4Text("relativeDataFolderName") }
                    .onFailure { ymetaWarning = MigrationWarning(0, "invalid_ymeta") }
                    .getOrNull()
                    ?.takeIf(::isSafeFolderSegment)
            }
        val candidates =
            safeEntries.filter { (name, _) ->
                name.endsWith("/Budget.yfull", ignoreCase = true) ||
                    name.equals("Budget.yfull", ignoreCase = true)
            }
        val preferred =
            if (dataFolder != null) {
                candidates.filter { (name, _) ->
                    name.contains("/$dataFolder/", ignoreCase = true) ||
                        name.startsWith("$dataFolder/", ignoreCase = true)
                }
            } else {
                candidates
            }
        val budgetEntry =
            preferred.maxByOrNull { (_, bytes) -> bytes.size }
                ?: throw IllegalArgumentException("No Budget.yfull found inside YNAB4 zip archive")
        val summary = stageBudgetYfull(decodeUtf8NoBom(budgetEntry.value), staging)
        return ymetaWarning?.let { summary.copy(warnings = listOf(it) + summary.warnings) } ?: summary
    }

    /** Parses a YNAB4 `Budget.yfull` JSON payload and stages alive transactions into [staging]. */
    fun stageBudgetYfull(
        yfullJson: String,
        staging: MigrationStagingStore,
    ): Ynab4ImportSummary {
        val root = json.parseToJsonElement(yfullJson.removePrefix("\uFEFF")).jsonObject
        val accounts = parseYnab4Accounts(root["accounts"] as? JsonArray)
        val accountNames = accounts.associate { it.entityId to it.name }
        val categories = parseYnab4Categories(root["masterCategories"] as? JsonArray)
        val categoryNames = categories.associate { it.entityId to "${it.groupName}: ${it.name}" } + BUILTIN_INCOME_CATEGORIES
        val liveCategoryIds = categories.map { it.entityId }.toSet()
        val payees = parseYnab4Payees(root["payees"] as? JsonArray)
        val allocations = parseYnab4MonthlyBudgets(root["monthlyBudgets"] as? JsonArray, liveCategoryIds)

        staging.initSchema()
        val state = Ynab4StageState(accountNames, categoryNames, payees, staging)
        var succeeded = false
        try {
            (root["transactions"] as? JsonArray)?.forEachIndexed { idx, element ->
                val obj = element as? JsonObject ?: return@forEachIndexed
                stageSingleTransaction(obj, idx + 1, state)
            }
            if (state.pending.isNotEmpty()) staging.flushRows(state.pending)
            staging.createIndex()
            succeeded = true
        } finally {
            if (!succeeded) runCatching { staging.clearRows() }
        }
        return Ynab4ImportSummary(
            accounts = accounts,
            categories = categories,
            payees = payees,
            allocations = allocations,
            transactionCount = state.staged,
            splitCount = state.splits,
            transferCount = state.transfers,
            skippedCount = state.skipped,
            warnings = state.warnings,
        )
    }

    private class Ynab4StageState(
        val accountNames: Map<String, String>,
        val categoryNames: Map<String, String>,
        val payees: Map<String, String>,
        val staging: MigrationStagingStore,
    ) {
        val warnings = mutableListOf<MigrationWarning>()
        val pending = mutableListOf<StagedTransaction>()
        var staged = 0
        var splits = 0
        var transfers = 0
        var skipped = 0
    }

    private data class ParentTxContext(
        val rowNum: Int,
        val entityId: String,
        val accountName: String,
        val date: String,
        val payeeName: String?,
        val cleared: Boolean,
        val flagTag: String,
        val memo: String,
    )

    private fun stageSingleTransaction(
        obj: JsonObject,
        rowNum: Int,
        state: Ynab4StageState,
    ) {
        if (obj.ynab4Bool("isTombstone")) return
        val date = parseMigrationDate(obj.ynab4Text("date").orEmpty())
        if (date == null || date < MIN_ACTUAL_DATE) {
            state.skipped++
            if (state.warnings.size < MAX_WARNINGS) {
                state.warnings += MigrationWarning(rowNum, if (date == null) "invalid_date" else "date_before_1995")
            }
            return
        }
        val accountName =
            state.accountNames[obj.ynab4Text("accountId")] ?: run {
                if (state.warnings.size < MAX_WARNINGS) state.warnings += MigrationWarning(rowNum, "missing_account")
                "Imported Account"
            }
        val ctx =
            ParentTxContext(
                rowNum = rowNum,
                entityId = obj.ynab4Text("entityId") ?: "row-$rowNum",
                accountName = accountName,
                date = date,
                payeeName = obj.ynab4Text("payeeId")?.let(state.payees::get),
                cleared = obj.ynab4Text("cleared")?.lowercase() != "uncleared",
                flagTag =
                    obj
                        .ynab4Text("flag")
                        ?.takeIf { it.isNotBlank() }
                        ?.let { "flag-${it.lowercase()}" }
                        .orEmpty(),
                memo = obj.ynab4Text("memo").orEmpty(),
            )
        val subTx =
            (obj["subTransactions"] as? JsonArray)
                ?.mapNotNull { it as? JsonObject }
                ?.filterNot { it.ynab4Bool("isTombstone") }
                .orEmpty()
        if (subTx.isNotEmpty()) stageSplitChildren(subTx, ctx, state) else stagePlainTransaction(obj, ctx, state)
    }

    private fun stageSplitChildren(
        subTx: List<JsonObject>,
        ctx: ParentTxContext,
        state: Ynab4StageState,
    ) {
        state.splits++
        subTx.forEachIndexed { childIdx, child ->
            val childAmount = parseMinorUnits(child.ynab4Text("amount").orEmpty())
            if (childAmount == null) {
                state.skipped++
                if (state.warnings.size < MAX_WARNINGS) state.warnings += MigrationWarning(ctx.rowNum, "invalid_amount")
                return@forEachIndexed
            }
            val childId = child.ynab4Text("entityId") ?: "${ctx.entityId}-sub-$childIdx"
            val childPayee = child.ynab4Text("payeeId")?.let(state.payees::get) ?: ctx.payeeName
            if (child.ynab4Text("transferTransactionId") != null) state.transfers++
            appendStaged(
                state,
                StagedTransaction(
                    source = MigrationSource.YNAB4,
                    accountName = ctx.accountName,
                    dateIso = ctx.date,
                    amountMinor = childAmount,
                    payeeName = childPayee,
                    importedPayee = childPayee,
                    categoryName = child.ynab4Text("categoryId")?.let(state.categoryNames::get),
                    notes = combineNotesAndTags(child.ynab4Text("memo") ?: ctx.memo, ctx.flagTag),
                    importedId = "ynab4:$childId",
                    cleared = ctx.cleared,
                ),
            )
        }
    }

    private fun stagePlainTransaction(
        obj: JsonObject,
        ctx: ParentTxContext,
        state: Ynab4StageState,
    ) {
        if (obj.ynab4Text("transferTransactionId") != null) state.transfers++
        val amount = parseMinorUnits(obj.ynab4Text("amount").orEmpty())
        if (amount == null) {
            state.skipped++
            if (state.warnings.size < MAX_WARNINGS) state.warnings += MigrationWarning(ctx.rowNum, "invalid_amount")
            return
        }
        appendStaged(
            state,
            StagedTransaction(
                source = MigrationSource.YNAB4,
                accountName = ctx.accountName,
                dateIso = ctx.date,
                amountMinor = amount,
                payeeName = ctx.payeeName,
                importedPayee = ctx.payeeName,
                categoryName = obj.ynab4Text("categoryId")?.let(state.categoryNames::get),
                notes = combineNotesAndTags(ctx.memo, ctx.flagTag),
                importedId = "ynab4:${ctx.entityId}",
                cleared = ctx.cleared,
            ),
        )
    }

    private fun appendStaged(
        state: Ynab4StageState,
        row: StagedTransaction,
    ) {
        state.pending += row
        state.staged++
        if (state.pending.size >= MIGRATION_BATCH_SIZE) state.staging.flushRows(state.pending)
    }

    internal fun isSafeZipPath(name: String): Boolean =
        name.isNotBlank() &&
            !name.contains('\u0000') &&
            !name.startsWith('/') &&
            !name.startsWith('\\') &&
            !(name.length >= 2 && name[0].isLetter() && name[1] == ':') &&
            !name.split('/', '\\').contains("..")
}
