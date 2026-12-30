package app.tandemforactual.data.store

import app.tandemforactual.data.actual.isWholeRecordCreate
import app.tandemforactual.data.database.OutboxOperationEntity
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject

/** Removes the rejected new transaction [operationId], inside the write transaction that stores its replacement. */
internal suspend fun LocalBudgetRepository.discardReplacedCreate(
    operationId: String,
    budgetId: String,
) {
    val outbox = database.outboxDao()
    val rejected =
        outbox.find(operationId)?.takeIf {
            it.budgetId == budgetId &&
                it.status == LocalWriteStatus.REJECTED.name.lowercase() &&
                it.action == LocalWriteAction.CREATE.name
        } ?: throw ReplacedWriteGoneException()
    outbox.put(
        rejected.copy(status = LocalWriteStatus.DISCARDED.name.lowercase(), lastErrorCode = "discarded-by-user", updatedAtEpochMs = now()),
    )
}

/** The error code of a request refused as malformed, before anything was written or its outcome stored. */
const val INVALID_REQUEST = "invalid_request"

/** Whether this is a new transaction that was refused for holding its whole local record, which can be sent again. */
fun OutboxOperationEntity.isRetryableRejectedCreate(): Boolean =
    status == LocalWriteStatus.REJECTED.name.lowercase() &&
        lastErrorCode == INVALID_REQUEST &&
        action == LocalWriteAction.CREATE.name &&
        isWholeRecordCreate(Json.parseToJsonElement(patchJson).jsonObject)
