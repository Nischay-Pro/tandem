package app.tandemforactual.data.store

import app.tandemforactual.data.database.BudgetRecordDao
import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.data.database.withNotes
import app.tandemforactual.data.json.longOrNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.put

internal fun JsonObject.toProjection(): LocalRecordProjection =
    LocalRecordProjection(
        recordDate = firstString("date", "recordDate"),
        accountId = firstString("account", "accountId"),
        categoryId = firstString("category", "categoryId"),
        payeeId = firstString("payee", "payeeId"),
        amountMinor = firstLong("amount", "amountMinor"),
        budgetMonth = firstString("month", "budgetMonth"),
    )

private fun JsonObject.firstString(vararg names: String): String? =
    names.firstNotNullOfOrNull { name ->
        (this[name] as? JsonPrimitive)?.takeIf { it.isString }?.content
    }

private fun JsonObject.firstLong(vararg names: String): Long? =
    names.firstNotNullOfOrNull { name ->
        (this[name] as? JsonPrimitive)?.takeUnless { it.isString }?.longOrNull
    }

internal suspend fun LocalBudgetRepository.applyLocalOverlay(
    dao: BudgetRecordDao,
    current: BudgetRecordEntity?,
    request: LocalWriteRequest,
) {
    val localDeleted = request.action == LocalWriteAction.DELETE
    val base =
        current?.copy(
            localJson = request.optimisticJson,
            localDeleted = localDeleted,
            remoteDeleted = if (request.action == LocalWriteAction.CREATE) false else current.remoteDeleted,
        ) ?: BudgetRecordEntity(
            budgetId = request.budgetId,
            recordType = request.recordType,
            recordId = request.recordId,
            remoteJson = null,
            remoteRevision = null,
            localJson = request.optimisticJson,
            localDeleted = localDeleted,
            remoteDeleted = false,
            syncGeneration = "",
            recordDate = null,
            accountId = null,
            categoryId = null,
            payeeId = null,
            amountMinor = null,
            budgetMonth = null,
        )
    val updated = transferByPayee(dao, base.withProjection(request.optimisticProjection).withOptimisticDetails(request))
    dao.put(updated)
    applySplitChildOverlays(dao, updated, request)
    hideTransferPartner(request)
    if (request.recordType == TRANSACTION_RECORD_TYPE) mirrorTransferSides(dao, updated)
}

private fun BudgetRecordEntity.withProjection(projection: LocalRecordProjection?): BudgetRecordEntity =
    if (projection == null) {
        this
    } else {
        copy(
            recordDate = projection.recordDate,
            accountId = projection.accountId,
            categoryId = projection.categoryId,
            payeeId = projection.payeeId,
            amountMinor = projection.amountMinor,
            budgetMonth = projection.budgetMonth,
        )
    }

private fun BudgetRecordEntity.withOptimisticDetails(request: LocalWriteRequest): BudgetRecordEntity {
    val json = request.optimisticJson ?: return this
    val metadata = parseDisplayMetadata(json)
    val searchMetadata = json.takeIf { request.recordType == "transaction" }?.let(::parseTransactionSearchMetadata)
    return copy(
        displayName = metadata?.displayName,
        cleared = searchMetadata?.cleared,
        reconciled = searchMetadata?.reconciled,
        approved = searchMetadata?.approved,
        matched = searchMetadata?.matched,
        transfer = searchMetadata?.transfer,
        isParent = searchMetadata?.isParent ?: false,
        sortOrder = searchMetadata?.sortOrder ?: newSortOrder(request),
        parentId = searchMetadata?.parentId ?: partsSplitFromId(request.recordId).takeIf { request.recordType == "transaction" },
    ).withNotes(metadata?.notes)
}

/**
 * Actual links a transfer's other side only once the edit reaches it, so until then the payee tells whether a transaction
 * is one. A split never is, only its lines, and a payee this device doesn't have leaves the answer as it was.
 *
 * [record] can't be the receiver: Kotlin/Native crashes on a suspend extension of a class with Room's index annotations.
 */
private suspend fun transferByPayee(
    dao: BudgetRecordDao,
    record: BudgetRecordEntity,
): BudgetRecordEntity {
    val json = record.localJson?.takeIf { record.recordType == TRANSACTION_RECORD_TYPE } ?: return record
    if (record.isParent || !parseSubtransactions(json).isNullOrEmpty()) return record.copy(transfer = false)
    val payee = record.payeeId?.let { dao.find(record.budgetId, "payee", it) ?: return record }
    return record.copy(transfer = payee?.body()?.displayString("transfer_acct") != null)
}

/** Actual gives a new transaction the time it was made as its `sort_order`, so it leads its day until Actual's own arrives. */
private fun BudgetRecordEntity.newSortOrder(request: LocalWriteRequest): Double =
    if (request.action == LocalWriteAction.CREATE) request.createdAtEpochMs.toDouble() else sortOrder
