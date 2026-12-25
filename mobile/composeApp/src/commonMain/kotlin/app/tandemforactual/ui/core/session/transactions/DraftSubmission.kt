package app.tandemforactual.ui.core.session.transactions

import app.tandemforactual.data.store.LocalWriteStatus
import app.tandemforactual.data.store.findRecord
import app.tandemforactual.data.store.findWrite
import app.tandemforactual.ui.core.COMMITTED_STATUS
import app.tandemforactual.ui.core.TRANSACTION_RECORD
import app.tandemforactual.ui.core.state.recordBody
import kotlin.uuid.Uuid
import kotlinx.serialization.json.JsonObject

/** The write states that settled without adding the entry, so the same draft can be saved again under a new id. */
private val FAILED_STATUSES =
    setOf(LocalWriteStatus.REJECTED, LocalWriteStatus.CONFLICT, LocalWriteStatus.DISCARDED, LocalWriteStatus.SUPERSEDED)
        .map { it.name.lowercase() }

/**
 * Whether the draft saved under [id] already has its entry: a write for it in the queue that wasn't turned down, or its
 * row in the budget. Null while the budget's data can't be read yet.
 */
internal suspend fun TransactionController.draftSaved(
    budgetId: String,
    id: String,
): Boolean? {
    val repository = host.repository ?: return null
    val write = repository.findWrite(id)
    return (write != null && write.status !in FAILED_STATUSES) || repository.findRecord(budgetId, TRANSACTION_RECORD, id) != null
}

/** The id the draft saves under: [id] while it is free to use, or a new one when an earlier try under it was turned down. */
internal suspend fun TransactionController.usableDraftId(id: String): String {
    val earlier = host.repository?.findWrite(id)
    return if (earlier != null && earlier.status in FAILED_STATUSES) Uuid.random().toString() else id
}

/** The entry a draft already has: whether Actual has it, and what it holds here. */
internal class SavedDraftEntry(
    val committed: Boolean,
    val body: JsonObject?,
)

internal suspend fun TransactionController.savedDraftEntry(
    budgetId: String,
    id: String,
): SavedDraftEntry? {
    val repository = host.repository ?: return null
    val write = repository.findWrite(id)
    val body = repository.findRecord(budgetId, TRANSACTION_RECORD, id)?.recordBody()
    return SavedDraftEntry(write?.status == COMMITTED_STATUS, body)
}
