package app.tandemforactual.ui.core.session.transactions

import app.tandemforactual.data.store.BulkTarget
import app.tandemforactual.data.store.LocalWriteAction
import app.tandemforactual.data.store.bulkDuplicatePatch
import app.tandemforactual.data.store.bulkDuplicateSources
import app.tandemforactual.ui.core.ID_FIELD
import app.tandemforactual.ui.core.IMPORTED_ID_FIELD
import app.tandemforactual.ui.core.IMPORTED_PAYEE_FIELD
import app.tandemforactual.ui.core.IS_CHILD_FIELD
import app.tandemforactual.ui.core.IS_PARENT_FIELD
import app.tandemforactual.ui.core.PARENT_ID_FIELD
import app.tandemforactual.ui.core.RECONCILED_FIELD
import app.tandemforactual.ui.core.SCHEDULE_FIELD
import app.tandemforactual.ui.core.STARTING_BALANCE_FIELD
import app.tandemforactual.ui.core.SUBTRANSACTIONS_FIELD
import app.tandemforactual.ui.core.TRANSFER_ID_FIELD
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_bulk_duplicated
import kotlin.uuid.Uuid
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/** Copies the selected transactions, each split whole and each transfer once, as one action. */
internal suspend fun TransactionController.duplicateTransactions(
    budgetId: String,
    ids: List<String>,
): Boolean {
    if (!canWriteBulk()) return false
    val verb = uiText(Res.string.session_bulk_duplicated)
    return runBulkBatches(budgetId, ids, verb) { selection, run ->
        val now = host.nowEpochMillis()
        val fresh = selection.targets.filter { target -> (target.parent ?: target).let { !it.seenBy(run) } }
        val (waiting, sources) = bulkDuplicateSources(fresh).partition { selection.hasWaitingPart(it.id) }
        sources.forEach { run.owners += listOfNotNull(it.id, it.body.bulkTransferId()) }
        val writes =
            sources.map { source ->
                val id = Uuid.random().toString()
                val patch = bulkDuplicatePatch(source.body)
                BulkWrite(
                    selection.bulkRequest(budgetId, id, LocalWriteAction.CREATE, null, null, patch, duplicateOptimistic(id, patch), now),
                )
            }
        BulkBatch(writes, waiting.size)
    }
}

private fun BulkTarget.seenBy(run: BulkRun): Boolean = id in run.owners || body.bulkTransferId() in run.owners

private fun JsonObject.bulkTransferId(): String? = (this[TRANSFER_ID_FIELD] as? JsonPrimitive)?.contentOrNull

private fun duplicateOptimistic(
    id: String,
    patch: JsonObject,
): JsonObject =
    JsonObject(
        patch +
            mapOf(
                ID_FIELD to JsonPrimitive(id),
                RECONCILED_FIELD to JsonPrimitive(false),
                IMPORTED_ID_FIELD to JsonNull,
                IMPORTED_PAYEE_FIELD to JsonNull,
                STARTING_BALANCE_FIELD to JsonNull,
                SCHEDULE_FIELD to JsonNull,
                TRANSFER_ID_FIELD to JsonNull,
                IS_PARENT_FIELD to JsonPrimitive(false),
                IS_CHILD_FIELD to JsonPrimitive(false),
                PARENT_ID_FIELD to JsonNull,
                SUBTRANSACTIONS_FIELD to (patch[SUBTRANSACTIONS_FIELD] ?: JsonArray(emptyList())),
            ),
    )
