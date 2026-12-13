package app.tandemforactual.ui.core.session.transactions

import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.LocalOperationConflictException
import app.tandemforactual.data.store.LocalWriteAction
import app.tandemforactual.data.store.LocalWriteRequest
import app.tandemforactual.data.store.enqueueWrite
import app.tandemforactual.data.store.findRecord
import app.tandemforactual.data.store.readPendingWrites
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.blockedTransactionEditMessage
import app.tandemforactual.ui.core.session.localStorageFailureMessage
import app.tandemforactual.ui.core.session.pendingTransactionEditMessage
import app.tandemforactual.ui.core.session.queuedTransactionCreateToEdit
import app.tandemforactual.ui.core.session.toProjection
import app.tandemforactual.ui.core.state.SplitEditLine
import app.tandemforactual.ui.core.state.unsentWrites
import app.tandemforactual.ui.design.inputs.MAX_TRANSACTION_AMOUNT_MINOR_UNITS
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_edit_transaction_wrong_account
import app.tandemforactual.ui.generated.resources.session_split_invalid
import app.tandemforactual.ui.generated.resources.session_split_save_failed
import app.tandemforactual.ui.generated.resources.session_split_stale
import kotlin.uuid.Uuid
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull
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
): Boolean {
    val invalid = uiText(Res.string.session_split_invalid).takeUnless { edit.isValid() }
    if (refuseTransactionWrite(uiText(Res.string.session_edit_transaction_wrong_account), invalid)) return false
    val localRepository = host.repository
    if (localRepository == null) {
        host.reportTransactionWriteMessage(uiText(Res.string.session_split_stale))
        return false
    }
    val pendingForRecord =
        localRepository
            .readPendingWrites(budgetId)
            .filter { it.recordType == "transaction" && it.recordId == edit.parentId }
    val blockingWrite = pendingForRecord.firstOrNull { it.status in setOf("sending", "uncertain", "conflict") }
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
    val current = localRepository.findRecord(budgetId, "transaction", edit.parentId)
    val baseJson = if (editingLocalCreate) current?.localJson else current?.remoteJson
    val revision = if (editingLocalCreate) null else current?.remoteRevision
    if (current == null || baseJson == null || current.isStaleEditBase(editingLocalCreate, revision)) {
        host.reportTransactionWriteMessage(uiText(Res.string.session_split_stale))
        return false
    }
    val base = runCatching { Json.parseToJsonElement(baseJson).jsonObject }.getOrNull() ?: return false
    val request = SplitEditRequest(budgetId, edit, base, editingLocalCreate, revision, baseJson)
    return saveSplitEdit(localRepository, request)
}

private class SplitEditRequest(
    val budgetId: String,
    val edit: SplitEdit,
    val base: JsonObject,
    val editingLocalCreate: Boolean,
    val revision: String?,
    val baseJson: String,
)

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
                val optimistic = JsonObject(request.base + patch + ("isParent" to JsonPrimitive(edit.lines.isNotEmpty())))
                val operationId = Uuid.random().toString()
                localRepository.enqueueWrite(
                    LocalWriteRequest(
                        operationId = operationId,
                        idempotencyKey = operationId,
                        budgetId = budgetId,
                        recordType = "transaction",
                        recordId = edit.parentId,
                        action = if (request.editingLocalCreate) LocalWriteAction.CREATE else LocalWriteAction.UPDATE,
                        baseRevision = request.revision,
                        baseSnapshotJson = if (request.editingLocalCreate) null else request.baseJson,
                        patchJson = if (request.editingLocalCreate) optimistic.toString() else patch.toString(),
                        optimisticJson = optimistic.toString(),
                        createdAtEpochMs = host.nowEpochMillis(),
                        optimisticProjection = optimistic.toProjection(),
                    ),
                )
                host.loadLocalRecords(budgetId)
                true
            }
        },
        { error ->
            if (error is LocalOperationConflictException) {
                host.reportTransactionWriteMessage(pendingTransactionEditMessage())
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
            (base["subtransactions"] as? JsonArray)
                .orEmpty()
                .mapNotNull { element ->
                    val line = element as? JsonObject ?: return@mapNotNull null
                    val id = (line["id"] as? JsonPrimitive)?.content ?: return@mapNotNull null
                    val notes = line["notes"]?.takeUnless { it == JsonNull } ?: return@mapNotNull null
                    id to notes
                }.toMap()
        put(
            "subtransactions",
            JsonArray(
                edit.lines.map { line ->
                    buildJsonObject {
                        line.id?.let { id ->
                            put("id", id)
                            existingLineNotes[id]?.let { put("notes", it) }
                        }
                        put("amount", line.amountMinor)
                        put("category", line.categoryId)
                    }
                },
            ),
        )
        if ((base["amount"] as? JsonPrimitive)?.longOrNull != edit.amountMinor) put("amount", edit.amountMinor)
        val notes = edit.notes.trim().ifEmpty { null }
        if ((base["notes"] as? JsonPrimitive)?.takeUnless { it is JsonNull }?.content != notes) put("notes", notes)
        if ((base["payee"] as? JsonPrimitive)?.takeUnless { it is JsonNull }?.content != edit.payeeId) put("payee", edit.payeeId)
        when {
            edit.lines.isEmpty() -> put("category", edit.unsplitCategoryId)
            base["category"].let { it != null && it != JsonNull } -> put("category", JsonNull)
        }
    }
