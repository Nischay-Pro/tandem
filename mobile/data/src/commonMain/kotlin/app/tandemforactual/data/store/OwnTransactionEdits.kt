package app.tandemforactual.data.store

import app.tandemforactual.data.actual.OwnEdit
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject

/**
 * The queued transaction edits named [operationIds], a page at a time, with each entry as it was before, for undoing
 * from the change history.
 */
suspend fun LocalBudgetRepository.ownTransactionEdits(
    budgetId: String,
    operationIds: List<String>,
): List<OwnEdit> =
    operationIds.chunked(QUERY_ID_CHUNK).flatMap { page ->
        database.outboxDao().findUpdatesWithBase(budgetId, TRANSACTION_RECORD_TYPE, page).map { write ->
            val patch = Json.parseToJsonElement(write.patchJson).jsonObject
            val base = Json.parseToJsonElement(write.baseSnapshotJson!!).jsonObject
            OwnEdit(write.operationId, patch, base)
        }
    }
