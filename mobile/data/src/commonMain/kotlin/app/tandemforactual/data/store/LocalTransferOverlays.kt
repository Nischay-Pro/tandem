package app.tandemforactual.data.store

import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.data.database.OutboxOperationEntity
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull

private const val TRANSFER_ID_FIELD = "transferId"
private const val IS_CHILD_FIELD = "isChild"

/** Hides the other side of a transfer as soon as one side is deleted, since Actual deletes both together. */
internal suspend fun LocalBudgetRepository.hideTransferPartner(request: LocalWriteRequest) {
    if (request.recordType != TRANSACTION_RECORD_TYPE || request.action != LocalWriteAction.DELETE) return
    val partner = transferPartner(request.budgetId, request.baseSnapshotJson) ?: return
    if (!partner.localDeleted) database.budgetRecordDao().put(partner.copy(localDeleted = true))
}

/** Brings the other side of a transfer back when the delete that hid it is undone or refused. */
internal suspend fun LocalBudgetRepository.restoreTransferPartner(operation: OutboxOperationEntity) {
    val partner = deletedPartnerWithoutWrites(operation) ?: return
    database.budgetRecordDao().put(partner.restoredFromRemote())
}

/** Records the other side of a transfer as deleted once Actual has deleted both sides. */
internal suspend fun LocalBudgetRepository.settleTransferPartner(
    operation: OutboxOperationEntity,
    generation: String,
) {
    val partner = deletedPartnerWithoutWrites(operation) ?: return
    val dao = database.budgetRecordDao()
    dao.applyTombstone(partner.budgetId, partner.recordType, partner.recordId, null, generation)
    dao.clearLocalOverlay(partner.budgetId, partner.recordType, partner.recordId)
}

private suspend fun LocalBudgetRepository.deletedPartnerWithoutWrites(operation: OutboxOperationEntity): BudgetRecordEntity? {
    if (operation.recordType != TRANSACTION_RECORD_TYPE || operation.action != LocalWriteAction.DELETE.name) return null
    val partner = transferPartner(operation.budgetId, operation.baseSnapshotJson)?.takeIf { it.localDeleted } ?: return null
    val ownWrite = database.outboxDao().findNewestUnresolvedForRecord(partner.budgetId, partner.recordType, partner.recordId)
    return partner.takeIf { ownWrite == null }
}

internal suspend fun LocalBudgetRepository.transferPartner(
    budgetId: String,
    deletedJson: String?,
): BudgetRecordEntity? = syncedTransferPartner(budgetId, deletedJson)?.first

/** The other side of a transfer as Actual has it, with its body. */
internal suspend fun LocalBudgetRepository.syncedTransferPartner(
    budgetId: String,
    deletedJson: String?,
): Pair<BudgetRecordEntity, JsonObject>? {
    val partnerId = deletedJson?.let(::transferIdOf) ?: return null
    val partner = database.budgetRecordDao().find(budgetId, TRANSACTION_RECORD_TYPE, partnerId) ?: return null
    val body = partner.remoteJson?.let(::jsonObjectOrNull) ?: return null
    return (partner to body).takeUnless { partner.remoteDeleted || (body[IS_CHILD_FIELD] as? JsonPrimitive)?.booleanOrNull == true }
}

internal fun transferIdOf(json: String): String? =
    (jsonObjectOrNull(json)?.get(TRANSFER_ID_FIELD) as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }

private fun jsonObjectOrNull(json: String): JsonObject? = Json.parseToJsonElement(json) as? JsonObject
