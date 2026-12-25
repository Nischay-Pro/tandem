package app.tandemforactual.ui.core.session

import app.tandemforactual.data.actual.createInput
import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.LocalWriteAction
import app.tandemforactual.data.store.WaitingPostedBillException
import app.tandemforactual.data.store.WaitingTransferSideException
import app.tandemforactual.data.store.findRecord
import app.tandemforactual.data.store.isWaitingPostedBill
import app.tandemforactual.data.store.waitingPostedBillIds
import app.tandemforactual.data.store.waitingTransferSideIds
import app.tandemforactual.data.store.waitingTransferSideOf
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
import app.tandemforactual.ui.core.TRANSACTION_RECORD
import app.tandemforactual.ui.core.TRANSFER_ID_FIELD
import app.tandemforactual.ui.core.UNCERTAIN_STATUS
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.signedAmount
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.state.isTransferPayee
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_edit_discarded
import app.tandemforactual.ui.generated.resources.session_pending_change_removed_uncertain
import app.tandemforactual.ui.generated.resources.session_transaction_needs_review
import app.tandemforactual.ui.generated.resources.session_transaction_posted_bill_waiting
import app.tandemforactual.ui.generated.resources.session_transaction_status_unknown
import app.tandemforactual.ui.generated.resources.session_transaction_syncing
import app.tandemforactual.ui.generated.resources.session_transaction_transfer_side_waiting
import app.tandemforactual.ui.generated.resources.session_transaction_transfer_side_waiting_unnamed
import app.tandemforactual.ui.generated.resources.session_transaction_waiting_to_sync
import app.tandemforactual.ui.generated.resources.transactions_deleted_in_actual_detail
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put

internal fun pendingTransactionEditMessage(): UiText = uiText(Res.string.session_transaction_waiting_to_sync)

internal fun postedBillWaitingMessage(): UiText = uiText(Res.string.session_transaction_posted_bill_waiting)

/** What a refused write says: a bill's waiting transaction has its own reason, other waiting changes the general one. */
internal fun conflictMessage(error: Throwable): UiText =
    when (error) {
        is WaitingPostedBillException -> postedBillWaitingMessage()
        is WaitingTransferSideException -> transferSideWaitingMessage(error.accountName)
        else -> pendingTransactionEditMessage()
    }

/** [stale] unless [id] is a transaction a waiting bill's post will create, which is what makes it look out of date. */
internal suspend fun LocalBudgetRepository.staleOrPostedBillMessage(
    budgetId: String,
    id: String,
    stale: UiText,
): UiText =
    when {
        isWaitingPostedBill(budgetId, id) -> {
            postedBillWaitingMessage()
        }

        else -> {
            val record = findRecord(budgetId, TRANSACTION_RECORD, id)
            when {
                record?.remoteDeleted == true -> uiText(Res.string.transactions_deleted_in_actual_detail)
                else -> record?.let { waitingTransferSideOf(it) }?.let { transferSideWaitingMessage(it.accountName) } ?: stale
            }
        }
    }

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

/** Whether the transaction is a transfer already, linked to its other side or, as an unsent one, only by its payee. */
internal fun isTransferRecord(
    body: JsonObject,
    payees: List<BudgetRecordEntity>,
): Boolean = body.stringValue(TRANSFER_ID_FIELD) != null || isTransferPayee(body.stringValue(PAYEE_FIELD), payees)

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
