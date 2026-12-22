package app.tandemforactual.data.store

import app.tandemforactual.data.actual.isWholeRecordCreate
import app.tandemforactual.data.database.OutboxOperationEntity
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject

/** Whether this is a new transaction that was refused for holding its whole local record, which can be sent again. */
fun OutboxOperationEntity.isRetryableRejectedCreate(): Boolean =
    status == LocalWriteStatus.REJECTED.name.lowercase() &&
        action == LocalWriteAction.CREATE.name &&
        isWholeRecordCreate(Json.parseToJsonElement(patchJson).jsonObject)
