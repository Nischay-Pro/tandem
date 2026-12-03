package app.tandemforactual.ui.core.session

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.data.store.LocalWriteAction
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.signedAmount
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_edit_discarded
import app.tandemforactual.ui.generated.resources.session_pending_change_removed_uncertain
import app.tandemforactual.ui.generated.resources.session_transaction_needs_review
import app.tandemforactual.ui.generated.resources.session_transaction_status_unknown
import app.tandemforactual.ui.generated.resources.session_transaction_syncing
import app.tandemforactual.ui.generated.resources.session_transaction_waiting_to_sync
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

internal fun pendingTransactionEditMessage(): UiText = uiText(Res.string.session_transaction_waiting_to_sync)

internal fun blockedTransactionEditMessage(status: String): UiText =
    when (status) {
        "conflict" -> uiText(Res.string.session_transaction_needs_review)
        "uncertain" -> uiText(Res.string.session_transaction_status_unknown)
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
                    it.status == "queued" &&
                    it.serverOperationId == null
            }?.operationId
    }

internal fun queuedTransactionCreateToEdit(pendingWrites: List<OutboxOperationEntity>): OutboxOperationEntity? =
    pendingWrites.firstOrNull {
        it.action == LocalWriteAction.CREATE.name &&
            it.status == "queued" &&
            it.serverOperationId == null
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
        val currentAmount = base.longValue("amount") ?: fallbackCurrentAmount
        val currentNotes = base.stringValue("notes") ?: ""
        if (signedAmount != currentAmount) put("amount", JsonPrimitive(signedAmount))
        if (notes != currentNotes) put("notes", JsonPrimitive(notes))
        if (removeSplit) put("subtransactions", JsonArray(emptyList()))
        details?.let { requested ->
            if (requested.accountId != base.stringValue("account")) put("account", JsonPrimitive(requested.accountId))
            if (requested.payeeId != base.stringValue("payee")) {
                put("payee", requested.payeeId?.let(::JsonPrimitive) ?: JsonNull)
            }
            if (requested.categoryId != base.stringValue("category")) {
                put("category", requested.categoryId?.let(::JsonPrimitive) ?: JsonNull)
            }
            if (requested.date != base.stringValue("date")) put("date", JsonPrimitive(requested.date))
        }
    }

internal fun discardedPendingWriteMessage(operationStatus: String?): UiText =
    if (operationStatus == "uncertain") {
        uiText(Res.string.session_pending_change_removed_uncertain)
    } else {
        uiText(Res.string.session_edit_discarded)
    }
