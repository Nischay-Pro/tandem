package app.tandemforactual.ui.core.session.transactions

import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.data.json.longOrNull
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.LocalOperationConflictException
import app.tandemforactual.data.store.LocalWriteAction
import app.tandemforactual.data.store.LocalWriteRequest
import app.tandemforactual.data.store.enqueueWrite
import app.tandemforactual.data.store.findRecord
import app.tandemforactual.data.store.hasWaitingPart
import app.tandemforactual.data.store.readPendingWritesFor
import app.tandemforactual.data.store.syncedPartIds
import app.tandemforactual.data.store.teachingCategories
import app.tandemforactual.ui.core.AMOUNT_FIELD
import app.tandemforactual.ui.core.CATEGORY_FIELD
import app.tandemforactual.ui.core.CONFLICT_STATUS
import app.tandemforactual.ui.core.ID_FIELD
import app.tandemforactual.ui.core.IS_PARENT_FIELD
import app.tandemforactual.ui.core.MAX_TRANSACTION_AMOUNT_MINOR_UNITS
import app.tandemforactual.ui.core.NOTES_FIELD
import app.tandemforactual.ui.core.PAYEE_FIELD
import app.tandemforactual.ui.core.SENDING_STATUS
import app.tandemforactual.ui.core.SUBTRANSACTIONS_FIELD
import app.tandemforactual.ui.core.TRANSACTION_RECORD
import app.tandemforactual.ui.core.TRANSFER_ACCT_COLUMN
import app.tandemforactual.ui.core.UNCERTAIN_STATUS
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.blockedTransactionEditMessage
import app.tandemforactual.ui.core.session.conflictMessage
import app.tandemforactual.ui.core.session.editedCreatePatch
import app.tandemforactual.ui.core.session.localStorageFailureMessage
import app.tandemforactual.ui.core.session.pendingTransactionEditMessage
import app.tandemforactual.ui.core.session.queuedTransactionCreateToEdit
import app.tandemforactual.ui.core.session.staleOrPostedBillMessage
import app.tandemforactual.ui.core.session.toProjection
import app.tandemforactual.ui.core.state.SplitEditLine
import app.tandemforactual.ui.core.state.recordBody
import app.tandemforactual.ui.core.state.stringValue
import app.tandemforactual.ui.core.state.unsentWrites
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_edit_transaction_wrong_account
import app.tandemforactual.ui.generated.resources.session_split_invalid
import app.tandemforactual.ui.generated.resources.session_split_save_failed
import app.tandemforactual.ui.generated.resources.session_split_stale
import app.tandemforactual.ui.generated.resources.session_split_transfer
import kotlin.uuid.Uuid
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put

/** The edit a split sends: its new lines, or none with [unsplitCategoryId] to make it one transaction again. */
internal data class SplitEdit(
    val parentId: String,
    val lines: List<SplitEditLine>,
    val amountMinor: Long,
    val notes: String,
    val payeeId: String?,
    val unsplitCategoryId: String? = null,
)

/**
 * Replaces a split's lines, and its amount, payee and notes when they changed, in one queued edit of the parent, so
 * Actual never sees a half-edited split.
 */
internal suspend fun TransactionController.updateSplit(
    budgetId: String,
    edit: SplitEdit,
    learnCategories: Boolean = false,
): Boolean {
    val invalid = uiText(Res.string.session_split_invalid).takeUnless { edit.isValid() }
    if (refuseTransactionWrite(uiText(Res.string.session_edit_transaction_wrong_account), invalid)) return false
    val localRepository = host.repository
    if (localRepository == null) {
        host.reportTransactionWriteMessage(uiText(Res.string.session_split_stale))
        return false
    }
    val pendingForRecord = localRepository.readPendingWritesFor(budgetId, TRANSACTION_RECORD, listOf(edit.parentId))
    val blockingWrite = pendingForRecord.firstOrNull { it.status in setOf(SENDING_STATUS, UNCERTAIN_STATUS, CONFLICT_STATUS) }
    if (blockingWrite != null) {
        host.reportTransactionWriteMessage(blockedTransactionEditMessage(blockingWrite.status))
        return false
    }
    val queuedCreate = queuedTransactionCreateToEdit(pendingForRecord)
    if (pendingForRecord.unsentWrites().any { it.operationId != queuedCreate?.operationId }) {
        host.reportTransactionWriteMessage(pendingTransactionEditMessage())
        return false
    }
    val editingLocalCreate = queuedCreate != null
    val current = localRepository.findRecord(budgetId, TRANSACTION_RECORD, edit.parentId)
    val baseJson = if (editingLocalCreate) current?.localJson else current?.remoteJson
    val revision = if (editingLocalCreate) null else current?.remoteRevision
    if (current == null || baseJson == null || current.isStaleEditBase(editingLocalCreate, revision)) {
        host.reportTransactionWriteMessage(
            localRepository.staleOrPostedBillMessage(budgetId, edit.parentId, uiText(Res.string.session_split_stale)),
        )
        return false
    }
    val base = runCatching { Json.parseToJsonElement(baseJson).jsonObject }.getOrNull() ?: return false
    val partWrites = localRepository.readPendingWritesFor(budgetId, TRANSACTION_RECORD, current.syncedPartIds())
    if (current.hasWaitingPart(partWrites.waitingTransactionIds())) {
        host.reportTransactionWriteMessage(pendingTransactionEditMessage())
        return false
    }
    if (splitsTransfer(base, edit)) {
        host.reportTransactionWriteMessage(uiText(Res.string.session_split_transfer))
        return false
    }
    val request = SplitEditRequest(budgetId, edit, base, queuedCreate, revision, baseJson, learnCategories)
    return saveSplitEdit(localRepository, request)
}

/** Whether [edit] would split a transfer, which would turn every part into a transfer of its own. A split made that way in Actual stays editable. */
private fun TransactionController.splitsTransfer(
    base: JsonObject,
    edit: SplitEdit,
): Boolean {
    val payee = host.payeeRecords.firstOrNull { it.recordId == edit.payeeId }?.recordBody()
    val alreadySplit = !(base[SUBTRANSACTIONS_FIELD] as? JsonArray).isNullOrEmpty() && base.stringValue(PAYEE_FIELD) == edit.payeeId
    return edit.lines.isNotEmpty() && !alreadySplit && payee?.stringValue(TRANSFER_ACCT_COLUMN) != null
}

private class SplitEditRequest(
    val budgetId: String,
    val edit: SplitEdit,
    val base: JsonObject,
    val queuedCreate: OutboxOperationEntity?,
    val revision: String?,
    val baseJson: String,
    val learnCategories: Boolean,
) {
    val editingLocalCreate get() = queuedCreate != null
}

private suspend fun TransactionController.saveSplitEdit(
    localRepository: LocalBudgetRepository,
    request: SplitEditRequest,
): Boolean {
    val budgetId = request.budgetId
    val edit = request.edit
    val patch = splitEditPatch(request.base, edit)
    return savingTransaction(
        {
            run {
                val optimistic = JsonObject(request.base + patch + (IS_PARENT_FIELD to JsonPrimitive(edit.lines.isNotEmpty())))
                val operationId = Uuid.random().toString()
                localRepository.enqueueWrite(
                    LocalWriteRequest(
                        operationId = operationId,
                        idempotencyKey = operationId,
                        budgetId = budgetId,
                        recordType = TRANSACTION_RECORD,
                        recordId = edit.parentId,
                        action = if (request.editingLocalCreate) LocalWriteAction.CREATE else LocalWriteAction.UPDATE,
                        baseRevision = request.revision,
                        baseSnapshotJson = if (request.editingLocalCreate) null else request.baseJson,
                        patchJson = (request.queuedCreate?.editedCreatePatch(patch) ?: patch).toString(),
                        optimisticJson = optimistic.toString(),
                        createdAtEpochMs = host.nowEpochMillis(),
                        optimisticProjection = optimistic.toProjection(),
                    ).let { if (request.learnCategories) it.teachingCategories() else it },
                )
                host.loadLocalRecords(budgetId)
                true
            }
        },
        { error ->
            if (error is LocalOperationConflictException) {
                host.reportTransactionWriteMessage(conflictMessage(error))
            } else {
                host.reportTransactionWriteMessage(localStorageFailureMessage(error, uiText(Res.string.session_split_save_failed)))
            }
            false
        },
    )
}

/** A non-zero amount within the largest allowed, and lines, if any, that are each non-zero and add up to it. */
internal fun SplitEdit.isValid(): Boolean {
    val allowed = -MAX_TRANSACTION_AMOUNT_MINOR_UNITS..MAX_TRANSACTION_AMOUNT_MINOR_UNITS
    return amountMinor != 0L &&
        amountMinor in allowed &&
        (
            lines.isEmpty() ||
                (lines.all { it.amountMinor != 0L && it.amountMinor in allowed } && lines.sumOf { it.amountMinor } == amountMinor)
        )
}

/** The lines, plus the parent's amount, payee and notes where they differ from [base], clearing the category of a new split. */
internal fun splitEditPatch(
    base: JsonObject,
    edit: SplitEdit,
): JsonObject =
    buildJsonObject {
        val existingLineNotes =
            (base[SUBTRANSACTIONS_FIELD] as? JsonArray)
                .orEmpty()
                .mapNotNull { element ->
                    val line = element as? JsonObject ?: return@mapNotNull null
                    val id = (line[ID_FIELD] as? JsonPrimitive)?.content ?: return@mapNotNull null
                    val notes = line[NOTES_FIELD]?.takeUnless { it == JsonNull } ?: return@mapNotNull null
                    id to notes
                }.toMap()
        put(
            SUBTRANSACTIONS_FIELD,
            JsonArray(
                edit.lines.map { line -> splitEditLineJson(line, existingLineNotes[line.id]) },
            ),
        )
        if ((base[AMOUNT_FIELD] as? JsonPrimitive)?.longOrNull != edit.amountMinor) put(AMOUNT_FIELD, edit.amountMinor)
        val notes = edit.notes.trim().ifEmpty { null }
        if ((base[NOTES_FIELD] as? JsonPrimitive)?.takeUnless { it is JsonNull }?.content != notes) put(NOTES_FIELD, notes)
        if ((base[PAYEE_FIELD] as? JsonPrimitive)?.takeUnless { it is JsonNull }?.content != edit.payeeId) put(PAYEE_FIELD, edit.payeeId)
        when {
            edit.lines.isEmpty() -> put(CATEGORY_FIELD, edit.unsplitCategoryId)
            base[CATEGORY_FIELD].let { it != null && it != JsonNull } -> put(CATEGORY_FIELD, JsonNull)
        }
    }

private fun splitEditLineJson(
    line: SplitEditLine,
    savedNotes: JsonElement?,
): JsonObject =
    buildJsonObject {
        line.id?.let { put(ID_FIELD, it) }
        put(AMOUNT_FIELD, line.amountMinor)
        put(CATEGORY_FIELD, line.categoryId?.takeIf(String::isNotBlank))
        val notes = savedNotes ?: line.notes.takeIf(String::isNotBlank)?.let { JsonPrimitive(it) }
        notes?.let { put(NOTES_FIELD, it) }
        line.payeeId?.let { put(PAYEE_FIELD, it) }
    }
