package app.tandemforactual.data.store

import app.tandemforactual.data.database.BudgetRecordDao
import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.data.database.withNotes
import app.tandemforactual.data.json.longOrNull
import app.tandemforactual.data.queued.PARENT_ID_FIELD
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put

internal const val TRANSACTION_RECORD_TYPE = "transaction"

/**
 * Keeps split child overlays in `budget_records` consistent with optimistic parent writes so reads that count a split by its
 * parts stay accurate before sync. Account balances count the split itself instead.
 */
internal suspend fun applySplitChildOverlays(
    dao: BudgetRecordDao,
    parent: BudgetRecordEntity,
    request: LocalWriteRequest,
) {
    if (request.recordType != TRANSACTION_RECORD_TYPE) return
    val existingChildren = dao.findSplitChildren(request.budgetId, request.recordId)
    if (request.action == LocalWriteAction.DELETE) {
        hideSplitChildren(dao, existingChildren)
        settleSplitOf(dao, parent)
        return
    }
    val subtransactions = request.optimisticJson?.let(::parseSubtransactions)
    when {
        parent.isParent && subtransactions != null -> {
            replaceSplitChildren(dao, parent, existingChildren, subtransactions)
        }

        parent.isParent && existingChildren.isNotEmpty() -> {
            propagateParentChanges(dao, parent, existingChildren)
        }

        !parent.isParent && existingChildren.isNotEmpty() -> {
            hideSplitChildren(dao, existingChildren)
        }
    }
}

/** Restores or removes child overlays associated with a parent transaction when rolling back a write. */
internal suspend fun restoreSplitChildOverlays(
    dao: BudgetRecordDao,
    budgetId: String,
    recordType: String,
    recordId: String,
) {
    if (recordType != TRANSACTION_RECORD_TYPE) return
    for (child in dao.findSplitChildren(budgetId, recordId)) {
        if (child.remoteJson == null) {
            dao.deleteLocalOverlay(budgetId, recordType, child.recordId)
        } else {
            dao.put(child.restoredFromRemote())
        }
    }
    dao.find(budgetId, recordType, recordId)?.let { settleSplitOf(dao, it) }
}

/**
 * Settles a split's parts once its write is committed: local-only parts go, and a part that exists in Actual drops its
 * overlay for what the committed split holds for it (or what was last read when it doesn't list it), so a later change
 * to it from another device is not hidden behind the overlay. A part the edit removed stays hidden until its delete arrives.
 */
internal suspend fun clearSyntheticSplitChildren(
    dao: BudgetRecordDao,
    budgetId: String,
    recordType: String,
    recordId: String,
    committedJson: String? = null,
) {
    if (recordType != TRANSACTION_RECORD_TYPE) return
    val committed = committedJson?.let(::parseSubtransactions).orEmpty().associateBy { it.stringField("id") }
    for (child in dao.findSplitChildren(budgetId, recordId)) {
        if (child.remoteJson == null) {
            dao.deleteLocalOverlay(budgetId, recordType, child.recordId)
        } else if (!child.localDeleted) {
            val fresh = committed[child.recordId]?.let { child.copy(remoteJson = it.toString()) } ?: child
            dao.put(fresh.restoredFromRemote())
        }
    }
}

private suspend fun replaceSplitChildren(
    dao: BudgetRecordDao,
    parent: BudgetRecordEntity,
    existingChildren: List<BudgetRecordEntity>,
    subtransactions: List<JsonObject>,
) {
    val existingById = existingChildren.associateBy { it.recordId }
    val keptIds = HashSet<String>(subtransactions.size)
    val updatedChildren =
        subtransactions.mapIndexed { index, line ->
            val childId = splitPartId(parent.recordId, index, line)
            keptIds += childId
            buildOptimisticChild(parent, existingById[childId], childId, line)
        }
    hideSplitChildren(dao, existingChildren.filter { it.recordId !in keptIds })
    if (updatedChildren.isNotEmpty()) dao.putAll(updatedChildren)
}

private suspend fun propagateParentChanges(
    dao: BudgetRecordDao,
    parent: BudgetRecordEntity,
    existingChildren: List<BudgetRecordEntity>,
) {
    val updated =
        existingChildren
            .filter { !it.localDeleted }
            .map { child ->
                val base = child.localJson ?: child.remoteJson
                child.copy(
                    localJson = base,
                    recordDate = parent.recordDate ?: child.recordDate,
                    accountId = parent.accountId ?: child.accountId,
                    cleared = parent.cleared ?: child.cleared,
                    reconciled = parent.reconciled ?: child.reconciled,
                )
            }
    if (updated.isNotEmpty()) dao.putAll(updated)
}

private suspend fun hideSplitChildren(
    dao: BudgetRecordDao,
    children: List<BudgetRecordEntity>,
) {
    for (child in children) {
        if (child.remoteJson == null) {
            dao.deleteLocalOverlay(child.budgetId, child.recordType, child.recordId)
        } else {
            dao.put(child.copy(localDeleted = true))
        }
    }
}

private fun buildOptimisticChild(
    parent: BudgetRecordEntity,
    existing: BudgetRecordEntity?,
    childId: String,
    line: JsonObject,
): BudgetRecordEntity {
    val accountId = line.stringField("account", "accountId") ?: parent.accountId
    val categoryId = line.stringField("category", "categoryId")
    val payeeId = line.stringField("payee", "payeeId") ?: existing?.payeeId ?: parent.payeeId
    val amountMinor = line.longField("amount", "amountMinor")
    val notes = line.stringField("notes")
    val childJson =
        buildJsonObject {
            put("id", childId)
            put(PARENT_ID_FIELD, parent.recordId)
            put("isParent", false)
            accountId?.let { put("account", it) }
            parent.recordDate?.let { put("date", it) }
            amountMinor?.let { put("amount", it) }
            categoryId?.let { put("category", it) }
            payeeId?.let { put("payee", it) }
            notes?.let { put("notes", it) }
            parent.cleared?.let { put("cleared", it) }
        }.toString()
    val base =
        existing?.copy(localJson = childJson, localDeleted = false) ?: BudgetRecordEntity(
            budgetId = parent.budgetId,
            recordType = TRANSACTION_RECORD_TYPE,
            recordId = childId,
            remoteJson = null,
            remoteRevision = null,
            localJson = childJson,
            localDeleted = false,
            remoteDeleted = false,
            syncGeneration = "",
            recordDate = null,
            accountId = null,
            categoryId = null,
            payeeId = null,
            amountMinor = null,
            budgetMonth = null,
        )
    val child =
        base.copy(
            recordDate = parent.recordDate,
            accountId = accountId,
            categoryId = categoryId,
            payeeId = payeeId,
            amountMinor = amountMinor,
            cleared = parent.cleared,
            reconciled = parent.reconciled,
            isParent = false,
            parentId = parent.recordId,
        )
    return child.withNotes(notes)
}

internal fun BudgetRecordEntity.restoredFromRemote(): BudgetRecordEntity {
    val remoteMetadata = parseDisplayMetadata(remoteJson)
    val searchMetadata = parseTransactionSearchMetadata(remoteJson)
    val projection =
        if (remoteDeleted) {
            null
        } else {
            remoteJson?.let { Json.parseToJsonElement(it).jsonObject.toProjection() }
        }
    return copy(
        localJson = null,
        localDeleted = false,
        recordDate = projection?.recordDate,
        accountId = projection?.accountId,
        categoryId = projection?.categoryId,
        payeeId = projection?.payeeId,
        amountMinor = projection?.amountMinor,
        budgetMonth = projection?.budgetMonth,
        displayName = remoteMetadata?.displayName,
        cleared = searchMetadata?.cleared,
        reconciled = searchMetadata?.reconciled,
        approved = searchMetadata?.approved,
        matched = searchMetadata?.matched,
        transfer = searchMetadata?.transfer,
        isParent = searchMetadata?.isParent ?: false,
        sortOrder = searchMetadata?.sortOrder ?: 0.0,
        parentId = searchMetadata?.parentId ?: partsSplitFromId(recordId).takeIf { recordType == TRANSACTION_RECORD_TYPE },
    ).withNotes(remoteMetadata?.notes)
}

internal fun parseSubtransactions(rawJson: String): List<JsonObject>? =
    runCatching {
        val obj = Json.parseToJsonElement(rawJson).jsonObject
        (obj["subtransactions"] as? JsonArray)?.mapNotNull { it as? JsonObject }
    }.getOrNull()

private fun JsonObject.stringField(vararg names: String): String? =
    names.firstNotNullOfOrNull { (this[it] as? JsonPrimitive)?.contentOrNull?.takeIf { s -> s.isNotBlank() } }

private fun JsonObject.longField(vararg names: String): Long? =
    names.firstNotNullOfOrNull { (this[it] as? JsonPrimitive)?.takeUnless { p -> p.isString }?.longOrNull }
