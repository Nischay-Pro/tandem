package app.tandemforactual.data.store

import app.tandemforactual.data.actual.isWholeRecordCreate
import app.tandemforactual.data.database.OutboxOperationEntity
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject

/** The error code of a request refused as malformed, before anything was written or its outcome stored. */
const val INVALID_REQUEST = "invalid_request"

/** Whether this is a new transaction that was refused for holding its whole local record, which can be sent again. */
fun OutboxOperationEntity.isRetryableRejectedCreate(): Boolean =
    status == LocalWriteStatus.REJECTED.name.lowercase() &&
        lastErrorCode == INVALID_REQUEST &&
        action == LocalWriteAction.CREATE.name &&
        isWholeRecordCreate(Json.parseToJsonElement(patchJson).jsonObject)
