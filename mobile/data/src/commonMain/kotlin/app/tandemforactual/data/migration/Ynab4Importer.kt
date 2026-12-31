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
    /** Whether overspending rolls over from this month, or null when the month leaves it as it was. */
    val carryover: Boolean?,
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
    /** Income held for next month, by the month it arrived in, as `YYYY-MM`. */
    val heldByMonth: Map<String, Long> = emptyMap(),
)

private const val DEFERRED_INCOME = "Category/__DeferredIncome__"
private const val MONTH_LENGTH = 7
private const val MAX_WARNINGS = 50
private val BUILTIN_INCOME_CATEGORIES = setOf("Category/__ImmediateIncome__", DEFERRED_INCOME)

/**
 * First-class YNAB4 (`Budget.yfull` JSON and zipped `.ynab4` folder) importer.
 * Reuses [parseMinorUnits] and [parseMigrationDate] for exact decimal/calendar validation and streams transactions
 * directly into [MigrationStagingStore] in [MIGRATION_BATCH_SIZE] batches.
 */
object Ynab4Importer {
    private val json = Json { ignoreUnknownKeys = true }

    /**
     * Reads a zipped `.ynab4` folder archive, rejects unsafe paths (zip-slip, drive letters, null bytes),
     * reads the shallowest `Budget.ymeta` to locate `relativeDataFolderName`, and stages alive transactions of the
     * most recent device with full knowledge, as Actual does.
     */
    fun stageZipArchive(
        zipBytes: ByteArray,
        staging: MigrationStagingStore,
    ): Ynab4ImportSummary {
        val (budget, ymetaWarning) = readZipArchive(zipBytes)
        val summary = stageBudgetYfull(budget, staging)
        return ymetaWarning?.let { summary.copy(warnings = listOf(it) + summary.warnings) } ?: summary
    }

    /** Refuses a file that isn't a zipped YNAB4 budget, so that nothing is made of it. */
    fun requireZipArchive(zipBytes: ByteArray) {
        readZipArchive(zipBytes)
    }

    private fun readZipArchive(zipBytes: ByteArray): Pair<String, MigrationWarning?> {
        val entries = ZipArchive.read(zipBytes)
        val safeEntries = entries.filterKeys(::isSafeZipPath)
        val ymeta =
            safeEntries.entries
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
        val root = ymeta?.key?.dropLast(YMETA_NAME.length).orEmpty()
        val budget = selectBudgetYfull(safeEntries, dataFolder?.let { root + it }, dataFolder)
        return decodeUtf8NoBom(budget) to ymetaWarning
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
        val categoryNames =
            categories.associate { it.entityId to "${it.groupName}: ${it.name}" } +
                BUILTIN_INCOME_CATEGORIES.associateWith { IMPORT_INCOME_CATEGORY }
        val incomeIds = categories.filter { it.isIncome }.map { it.entityId }.toSet() + BUILTIN_INCOME_CATEGORIES
        val liveCategoryIds = categories.map { it.entityId }.toSet()
        val payees = parseYnab4Payees(root["payees"] as? JsonArray)
        val allocations = parseYnab4MonthlyBudgets(root["monthlyBudgets"] as? JsonArray, liveCategoryIds)

        staging.initSchema()
        val state =
            Ynab4StageState(
                accountNames,
                categoryNames,
                incomeIds,
                payees,
                staging,
                accounts.filter { it.onBudget }.map { it.name }.toSet(),
            )
        var succeeded = false
        try {
            (root["transactions"] as? JsonArray)?.forEachIndexed { idx, element ->
                val obj = element as? JsonObject ?: return@forEachIndexed
                stageSingleTransaction(obj, idx + 1, state)
            }
            if (state.pending.isNotEmpty()) staging.flushRows(state.pending)
            succeeded = true
        } finally {
            if (!succeeded) runCatching { staging.dropTables() }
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
            heldByMonth = state.held,
        )
    }

    private class Ynab4StageState(
        val accountNames: Map<String, String>,
        val categoryNames: Map<String, String>,
        val incomeIds: Set<String>,
        val payees: Map<String, String>,
        val staging: MigrationStagingStore,
        val onBudgetAccounts: Set<String>,
    ) {
        val held = mutableMapOf<String, Long>()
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
            val row =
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
                )
            appendStaged(state, marked(row, child, childId, state))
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
        val row =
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
            )
        appendStaged(state, marked(row, obj, ctx.entityId, state))
    }

    private fun marked(
        row: StagedTransaction,
        obj: JsonObject,
        entityId: String,
        state: Ynab4StageState,
    ): StagedTransaction {
        val other = obj.ynab4Text("transferTransactionId")
        val otherAccount = obj.ynab4Text("targetAccountId")?.let(state.accountNames::get)
        val linked = other != null && otherAccount != null
        val categoryId = obj.ynab4Text("categoryId")
        if (categoryId == DEFERRED_INCOME && row.accountName in state.onBudgetAccounts) {
            val month = row.dateIso.take(MONTH_LENGTH)
            state.held[month] = (state.held[month] ?: 0L) + row.amountMinor
        }
        return row.copy(
            income = categoryId in state.incomeIds,
            transferAccount = otherAccount.takeIf { linked },
            transferKey = listOfNotNull(entityId, other).sorted().joinToString("|").takeIf { linked },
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
