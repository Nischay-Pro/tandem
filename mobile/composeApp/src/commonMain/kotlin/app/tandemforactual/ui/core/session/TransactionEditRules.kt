package app.tandemforactual.ui.core.session

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import app.tandemforactual.data.actual.createInput
import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.data.store.LocalWriteAction
import app.tandemforactual.ui.core.ACCOUNT_FIELD
import app.tandemforactual.ui.core.AMOUNT_FIELD
import app.tandemforactual.ui.core.CATEGORY_FIELD
import app.tandemforactual.ui.core.CONFLICT_STATUS
import app.tandemforactual.ui.core.DATE_FIELD
import app.tandemforactual.ui.core.NOTES_FIELD
import app.tandemforactual.ui.core.PAYEE_FIELD
import app.tandemforactual.ui.core.PAYEE_NAME_COLUMN
import app.tandemforactual.ui.core.QUEUED_STATUS
import app.tandemforactual.ui.core.SUBTRANSACTIONS_FIELD
import app.tandemforactual.ui.core.TRANSFER_ACCT_COLUMN
import app.tandemforactual.ui.core.TRANSFER_ID_FIELD
import app.tandemforactual.ui.core.UNCERTAIN_STATUS
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.signedAmount
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.state.recordBody
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_edit_discarded
import app.tandemforactual.ui.generated.resources.session_pending_change_removed_uncertain
import app.tandemforactual.ui.generated.resources.session_transaction_needs_review
import app.tandemforactual.ui.generated.resources.session_transaction_status_unknown
import app.tandemforactual.ui.generated.resources.session_transaction_syncing
import app.tandemforactual.ui.generated.resources.session_transaction_waiting_to_sync
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put

internal fun pendingTransactionEditMessage(): UiText = uiText(Res.string.session_transaction_waiting_to_sync)

internal fun blockedTransactionEditMessage(status: String): UiText =
    when (status) {
        CONFLICT_STATUS -> uiText(Res.string.session_transaction_needs_review)
        UNCERTAIN_STATUS -> uiText(Res.string.session_transaction_status_unknown)
        else -> uiText(Res.string.session_transaction_syncing)
    }

internal fun queuedTransactionEditToDiscardForNoOp(
    pendingWrites: List<OutboxOperationEntity>,
    editingLocalCreate: Boolean,
): String? =
    if (editingLocalCreate) {
        null
    } else {
        pendingWrites
            .firstOrNull {
                it.action == LocalWriteAction.UPDATE.name &&
                    it.status == QUEUED_STATUS &&
                    it.serverOperationId == null
            }?.operationId
    }

internal fun queuedTransactionCreateToEdit(pendingWrites: List<OutboxOperationEntity>): OutboxOperationEntity? =
    pendingWrites.firstOrNull {
        it.action == LocalWriteAction.CREATE.name &&
            it.status == QUEUED_STATUS &&
            it.serverOperationId == null
    }

/** This queued create with [edit] on top. It keeps what the local record can't show, such as a new payee's name until the payee changes. */
internal fun OutboxOperationEntity.editedCreatePatch(edit: JsonObject): JsonObject {
    val queued = createInput(Json.parseToJsonElement(patchJson).jsonObject)
    val edited = (if (PAYEE_FIELD in edit) queued - PAYEE_NAME_COLUMN else queued) + edit
    val unsplit = (edited[SUBTRANSACTIONS_FIELD] as? JsonArray)?.isEmpty() == true
    return JsonObject(if (unsplit) edited - SUBTRANSACTIONS_FIELD else edited)
}

/** Whether the transaction is a transfer already. An unsent one has no other side yet, so its payee tells. */
internal fun isTransferRecord(
    body: JsonObject,
    queuedCreate: OutboxOperationEntity?,
    payees: List<BudgetRecordEntity>,
): Boolean {
    val payee = payees.firstOrNull { queuedCreate != null && it.recordId == body.stringValue(PAYEE_FIELD) }
    return body.stringValue(TRANSFER_ID_FIELD) != null || payee?.recordBody()?.stringValue(TRANSFER_ACCT_COLUMN) != null
}

internal fun buildTransactionEditPatch(
    base: JsonObject,
    signedAmount: Long,
    fallbackCurrentAmount: Long?,
    notes: String,
    details: TransactionEditDetails?,
    removeSplit: Boolean = false,
): JsonObject =
    buildJsonObject {
        val currentAmount = base.longValue(AMOUNT_FIELD) ?: fallbackCurrentAmount
        val currentNotes = base.stringValue(NOTES_FIELD) ?: ""
        if (signedAmount != currentAmount) put(AMOUNT_FIELD, JsonPrimitive(signedAmount))
        if (notes != currentNotes) put(NOTES_FIELD, JsonPrimitive(notes))
        if (removeSplit) put(SUBTRANSACTIONS_FIELD, JsonArray(emptyList()))
        details?.let { requested ->
            if (requested.accountId != base.stringValue(ACCOUNT_FIELD)) put(ACCOUNT_FIELD, JsonPrimitive(requested.accountId))
            if (requested.payeeId != base.stringValue(PAYEE_FIELD)) {
                put(PAYEE_FIELD, requested.payeeId?.let(::JsonPrimitive) ?: JsonNull)
            }
            if (requested.categoryId != base.stringValue(CATEGORY_FIELD)) {
                put(CATEGORY_FIELD, requested.categoryId?.let(::JsonPrimitive) ?: JsonNull)
            }
            if (requested.date != base.stringValue(DATE_FIELD)) put(DATE_FIELD, JsonPrimitive(requested.date))
        }
    }

internal fun discardedPendingWriteMessage(operationStatus: String?): UiText =
    if (operationStatus == UNCERTAIN_STATUS) {
        uiText(Res.string.session_pending_change_removed_uncertain)
    } else {
        uiText(Res.string.session_edit_discarded)
    }
