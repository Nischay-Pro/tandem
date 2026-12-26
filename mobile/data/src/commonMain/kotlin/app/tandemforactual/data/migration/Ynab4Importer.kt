@file:Suppress("CyclomaticComplexMethod", "LongMethod", "TooManyFunctions")

package app.tandemforactual.data.migration

import app.tandemforactual.data.actual.ZipArchive
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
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

private val MONTH_REGEX = Regex("^\\d{4}-(0[1-9]|1[0-2])$")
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
        val dataFolder =
            ymeta?.let { entry ->
                runCatching { json.parseToJsonElement(decodeUtf8NoBom(entry.value)).jsonObject.text("relativeDataFolderName") }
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
        return stageBudgetYfull(decodeUtf8NoBom(budgetEntry.value), staging)
    }

    /** Parses a YNAB4 `Budget.yfull` JSON payload and stages alive transactions into [staging]. */
    fun stageBudgetYfull(
        yfullJson: String,
        staging: MigrationStagingStore,
    ): Ynab4ImportSummary {
        val root = json.parseToJsonElement(yfullJson.removePrefix("\uFEFF")).jsonObject
        val accounts = parseAccounts(root["accounts"] as? JsonArray)
        val accountNames = accounts.associate { it.entityId to it.name }
        val categories = parseCategories(root["masterCategories"] as? JsonArray)
        val categoryNames = categories.associate { it.entityId to "${it.groupName}: ${it.name}" } + BUILTIN_INCOME_CATEGORIES
        val liveCategoryIds = categories.map { it.entityId }.toSet()
        val payees = parsePayees(root["payees"] as? JsonArray)
        val allocations = parseMonthlyBudgets(root["monthlyBudgets"] as? JsonArray, liveCategoryIds)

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
        if (obj.bool("isTombstone")) return
        val date = parseMigrationDate(obj.text("date").orEmpty())
        if (date == null || date < MIN_ACTUAL_DATE) {
            state.skipped++
            if (state.warnings.size < MAX_WARNINGS) {
                state.warnings += MigrationWarning(rowNum, if (date == null) "invalid_date" else "date_before_1995")
            }
            return
        }
        val accountName =
            state.accountNames[obj.text("accountId")] ?: run {
                if (state.warnings.size < MAX_WARNINGS) state.warnings += MigrationWarning(rowNum, "missing_account")
                "Imported Account"
            }
        val ctx =
            ParentTxContext(
                rowNum = rowNum,
                entityId = obj.text("entityId") ?: "row-$rowNum",
                accountName = accountName,
                date = date,
                payeeName = obj.text("payeeId")?.let(state.payees::get),
                cleared = obj.text("cleared")?.lowercase() != "uncleared",
                flagTag =
                    obj
                        .text("flag")
                        ?.takeIf { it.isNotBlank() }
                        ?.let { "flag-${it.lowercase()}" }
                        .orEmpty(),
                memo = obj.text("memo").orEmpty(),
            )
        val subTx =
            (obj["subTransactions"] as? JsonArray)
                ?.mapNotNull { it as? JsonObject }
                ?.filterNot { it.bool("isTombstone") }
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
            val childAmount = parseMinorUnits(child.numberText("amount").orEmpty())
            if (childAmount == null) {
                state.skipped++
                if (state.warnings.size < MAX_WARNINGS) state.warnings += MigrationWarning(ctx.rowNum, "invalid_amount")
                return@forEachIndexed
            }
            val childId = child.text("entityId") ?: "${ctx.entityId}-sub-$childIdx"
            val childPayee = child.text("payeeId")?.let(state.payees::get) ?: ctx.payeeName
            if (child.text("transferTransactionId") != null) state.transfers++
            appendStaged(
                state,
                StagedTransaction(
                    source = MigrationSource.YNAB4,
                    accountName = ctx.accountName,
                    dateIso = ctx.date,
                    amountMinor = childAmount,
                    payeeName = childPayee,
                    importedPayee = childPayee,
                    categoryName = child.text("categoryId")?.let(state.categoryNames::get),
                    notes = combineNotesAndTags(child.text("memo") ?: ctx.memo, ctx.flagTag),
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
        if (obj.text("transferTransactionId") != null) state.transfers++
        val amount = parseMinorUnits(obj.numberText("amount").orEmpty())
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
                categoryName = obj.text("categoryId")?.let(state.categoryNames::get),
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

    private fun isSafeFolderSegment(segment: String): Boolean =
        segment.isNotBlank() && segment != "." && segment != ".." && !segment.contains('/') && !segment.contains('\\') &&
            !segment.contains('\u0000')

    private fun decodeUtf8NoBom(bytes: ByteArray): String = bytes.decodeToString().removePrefix("\uFEFF")

    private fun parseAccounts(array: JsonArray?): List<Ynab4Account> =
        array
            ?.mapNotNull { it as? JsonObject }
            ?.filterNot { it.bool("isTombstone") }
            ?.mapNotNull { obj ->
                val id = obj.text("entityId") ?: return@mapNotNull null
                val name = obj.text("accountName") ?: return@mapNotNull null
                Ynab4Account(id, name, onBudget = obj.bool("onBudget"), hidden = obj.bool("hidden"))
            }.orEmpty()

    private fun parseCategories(array: JsonArray?): List<Ynab4Category> {
        val out = mutableListOf<Ynab4Category>()
        array?.mapNotNull { it as? JsonObject }?.filterNot { it.bool("isTombstone") }?.forEach { group ->
            val groupName = group.text("name") ?: return@forEach
            val isIncome = group.text("type").equals("INFLOW", ignoreCase = true)
            (group["subCategories"] as? JsonArray)
                ?.mapNotNull { it as? JsonObject }
                ?.filterNot { it.bool("isTombstone") }
                ?.forEach { sub ->
                    val id = sub.text("entityId") ?: return@forEach
                    val name = sub.text("name") ?: return@forEach
                    out += Ynab4Category(id, groupName, name, isIncome)
                }
        }
        return out
    }

    private fun parsePayees(array: JsonArray?): Map<String, String> =
        array
            ?.mapNotNull { it as? JsonObject }
            ?.filterNot { it.bool("isTombstone") }
            ?.mapNotNull { obj ->
                val id = obj.text("entityId") ?: return@mapNotNull null
                val name = obj.text("name") ?: return@mapNotNull null
                id to name
            }?.toMap()
            .orEmpty()

    private fun parseMonthlyBudgets(
        array: JsonArray?,
        liveCategoryIds: Set<String>,
    ): List<Ynab4MonthlyAllocation> {
        val dedup = LinkedHashMap<Pair<String, String>, Ynab4MonthlyAllocation>()
        array?.mapNotNull { it as? JsonObject }?.filterNot { it.bool("isTombstone") }?.forEach { monthObj ->
            val month = monthObj.text("month")?.take(7)?.takeIf { MONTH_REGEX.matches(it) } ?: return@forEach
            (monthObj["monthlySubCategoryBudgets"] as? JsonArray)
                ?.mapNotNull { it as? JsonObject }
                ?.filterNot { it.bool("isTombstone") }
                ?.forEach { sub ->
                    val catId = sub.text("categoryId") ?: return@forEach
                    if (catId !in liveCategoryIds) return@forEach
                    val amount = parseMinorUnits(sub.numberText("budgeted").orEmpty()) ?: return@forEach
                    val carryover = sub.text("overspendingHandling").equals("Confined", ignoreCase = true)
                    dedup[month to catId] = Ynab4MonthlyAllocation(month, catId, amount, carryover)
                }
        }
        return dedup.values.toList()
    }

    private fun JsonObject.text(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull

    private fun JsonObject.numberText(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull

    private fun JsonObject.bool(key: String): Boolean = (this[key] as? JsonPrimitive)?.booleanOrNull ?: false
}
