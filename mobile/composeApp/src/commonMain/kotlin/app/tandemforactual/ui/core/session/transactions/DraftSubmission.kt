package app.tandemforactual.ui.core.session.transactions

import app.tandemforactual.data.store.LocalWriteStatus
import app.tandemforactual.data.store.createdIdsAmong
import app.tandemforactual.data.store.findCurrentWrite
import app.tandemforactual.data.store.findRecord
import app.tandemforactual.data.store.readPendingWritesFor
import app.tandemforactual.ui.core.ACCOUNT_FIELD
import app.tandemforactual.ui.core.AMOUNT_FIELD
import app.tandemforactual.ui.core.CATEGORY_FIELD
import app.tandemforactual.ui.core.DATE_FIELD
import app.tandemforactual.ui.core.NOTES_FIELD
import app.tandemforactual.ui.core.PAYEE_FIELD
import app.tandemforactual.ui.core.SUBTRANSACTIONS_FIELD
import app.tandemforactual.ui.core.TRANSACTION_RECORD
import app.tandemforactual.ui.core.format.normalizeTransactionDate
import app.tandemforactual.ui.core.state.NewSplitPart
import app.tandemforactual.ui.core.state.longValue
import app.tandemforactual.ui.core.state.ownPayee
import app.tandemforactual.ui.core.state.recordBody
import app.tandemforactual.ui.core.state.stringValue
import app.tandemforactual.ui.core.state.transactionTakesCategory
import kotlin.uuid.Uuid
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject

/** The write states that settled without adding the entry, so the same draft can be saved again under a new id. */
private val FAILED_STATUSES =
    setOf(LocalWriteStatus.REJECTED, LocalWriteStatus.CONFLICT, LocalWriteStatus.DISCARDED, LocalWriteStatus.SUPERSEDED)
        .map { it.name.lowercase() }

/**
 * Whether the draft saved under [id] already has its entry: a write for it in the queue that wasn't turned down, or its
 * row in the budget. After a write was turned down the local row is only what was tried, so just Actual's copy counts.
 * Null while the budget's data can't be read yet.
 */
internal suspend fun TransactionController.draftSaved(
    budgetId: String,
    id: String,
): Boolean? {
    val repository = host.repository ?: return null
    val write = repository.findCurrentWrite(id)
    val record = repository.findRecord(budgetId, TRANSACTION_RECORD, id)
    return when {
        write != null && write.status in FAILED_STATUSES && hasLiveWriteFor(budgetId, id) -> true
        write == null -> record != null
        write.status in FAILED_STATUSES -> record?.remoteJson != null
        else -> true
    }
}

/** The id the draft saves under: [id] while it is free to use, or a new one when an earlier try under it was turned down. */
internal suspend fun TransactionController.usableDraftId(
    budgetId: String,
    id: String,
): String {
    val earlier = host.repository?.findCurrentWrite(id)
    val turnedDown = earlier != null && earlier.status in FAILED_STATUSES && !hasLiveWriteFor(budgetId, id)
    return if (turnedDown) Uuid.random().toString() else id
}

/** Whether a write for the entry still stands, as when undoing a bulk edit brought its create back under a new operation id. */
private suspend fun TransactionController.hasLiveWriteFor(
    budgetId: String,
    recordId: String,
): Boolean =
    host.repository
        ?.readPendingWritesFor(budgetId, TRANSACTION_RECORD, listOf(recordId))
        .orEmpty()
        .any { it.status !in FAILED_STATUSES }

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
    val record = repository.findRecord(budgetId, TRANSACTION_RECORD, id)
    return SavedDraftEntry(record?.remoteJson != null, record?.recordBody())
}

/** What the form holds for a draft, as it would be saved. */
internal class DraftForm(
    val amount: Long?,
    val accountId: String?,
    val date: String,
    val payeeId: String?,
    val categoryId: String?,
    val notes: String,
    val split: List<NewSplitPart>?,
)

/** The entry's split lines, or null when it has none: an entry without a split is stored with an empty list. */
internal fun JsonObject.storedSplit(): List<NewSplitPart>? {
    val parentPayee = stringValue(PAYEE_FIELD)
    val lines = (get(SUBTRANSACTIONS_FIELD) as? JsonArray)?.mapNotNull { it as? JsonObject }?.takeIf { it.isNotEmpty() }
    return lines?.map { line ->
        NewSplitPart(
            line.longValue(AMOUNT_FIELD) ?: 0L,
            line.stringValue(CATEGORY_FIELD).orEmpty(),
            line.stringValue(NOTES_FIELD).orEmpty().trim(),
            line.stringValue(PAYEE_FIELD).ownPayee(parentPayee),
        )
    }
}

/** Whether the entry's row already holds what [form] would save, split lines included and new records by their real ids. */
internal suspend fun TransactionController.draftMatches(
    body: JsonObject,
    form: DraftForm,
): Boolean {
    val created =
        host.repository
            ?.createdIdsAmong(newTransactionIds(form.accountId.orEmpty(), form.payeeId, form.categoryId, form.split))
            .orEmpty()
    val accountId = created.real(form.accountId)
    val payeeId = created.real(form.payeeId)
    val takesCategory = transactionTakesCategory(accountId, payeeId, host.accountRecords, host.payeeRecords)
    val category = created.real(form.categoryId).takeIf { form.split == null && takesCategory }
    val lines =
        form.split
            ?.withRealIds(created)
            ?.map { it.copy(notes = it.notes.trim(), payeeId = it.payeeId.ownPayee(payeeId)) }
    return body.longValue(AMOUNT_FIELD) == form.amount &&
        body.stringValue(ACCOUNT_FIELD) == accountId &&
        body.stringValue(DATE_FIELD) == normalizeTransactionDate(form.date) &&
        body.stringValue(PAYEE_FIELD) == payeeId &&
        body.stringValue(CATEGORY_FIELD) == category &&
        body.stringValue(NOTES_FIELD).orEmpty() == form.notes &&
        body.storedSplit() == lines
}
