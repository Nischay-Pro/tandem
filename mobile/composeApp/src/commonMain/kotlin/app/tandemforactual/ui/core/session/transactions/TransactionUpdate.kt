package app.tandemforactual.ui.core.session.transactions

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.data.store.BudgetDisplaySettings
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.LocalOperationConflictException
import app.tandemforactual.data.store.LocalWriteAction
import app.tandemforactual.data.store.LocalWriteRequest
import app.tandemforactual.data.store.createdIdsAmong
import app.tandemforactual.data.store.discardWrite
import app.tandemforactual.data.store.enqueueWrite
import app.tandemforactual.data.store.findRecord
import app.tandemforactual.data.store.hasWaitingPart
import app.tandemforactual.data.store.readPendingWritesFor
import app.tandemforactual.data.store.syncedPartIds
import app.tandemforactual.data.store.teachesCategories
import app.tandemforactual.data.store.teachingCategories
import app.tandemforactual.ui.core.CATEGORY_FIELD
import app.tandemforactual.ui.core.CLOSED_FIELD
import app.tandemforactual.ui.core.CONFLICT_STATUS
import app.tandemforactual.ui.core.INCOME
import app.tandemforactual.ui.core.IS_PARENT_FIELD
import app.tandemforactual.ui.core.MAX_TRANSACTION_AMOUNT_MINOR_UNITS
import app.tandemforactual.ui.core.SENDING_STATUS
import app.tandemforactual.ui.core.SUBTRANSACTIONS_FIELD
import app.tandemforactual.ui.core.TRANSACTION_RECORD
import app.tandemforactual.ui.core.TRANSFER
import app.tandemforactual.ui.core.TRANSFER_ACCT_COLUMN
import app.tandemforactual.ui.core.UNCERTAIN_STATUS
import app.tandemforactual.ui.core.format.TransactionDateValidationStatus
import app.tandemforactual.ui.core.format.formatCurrency
import app.tandemforactual.ui.core.format.parseAmountMinorUnits
import app.tandemforactual.ui.core.format.signedAmount
import app.tandemforactual.ui.core.format.transactionAmountInputError
import app.tandemforactual.ui.core.format.transactionDateValidationMessage
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.format.validateTransactionDate
import app.tandemforactual.ui.core.session.TransactionEditDetails
import app.tandemforactual.ui.core.session.blockedTransactionEditMessage
import app.tandemforactual.ui.core.session.buildTransactionEditPatch
import app.tandemforactual.ui.core.session.conflictMessage
import app.tandemforactual.ui.core.session.editedCreatePatch
import app.tandemforactual.ui.core.session.isTransferRecord
import app.tandemforactual.ui.core.session.localStorageFailureMessage
import app.tandemforactual.ui.core.session.pendingTransactionEditMessage
import app.tandemforactual.ui.core.session.queuedTransactionCreateToEdit
import app.tandemforactual.ui.core.session.queuedTransactionEditToDiscardForNoOp
import app.tandemforactual.ui.core.session.recoverExpected
import app.tandemforactual.ui.core.session.staleOrPostedBillMessage
import app.tandemforactual.ui.core.session.storageSwappedSinceAsked
import app.tandemforactual.ui.core.session.stringValue
import app.tandemforactual.ui.core.session.toProjection
import app.tandemforactual.ui.core.state.booleanValue
import app.tandemforactual.ui.core.state.recordBody
import app.tandemforactual.ui.core.state.transactionTakesCategory
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_amount_largest
import app.tandemforactual.ui.generated.resources.session_amount_positive
import app.tandemforactual.ui.generated.resources.session_budget_data_unavailable
import app.tandemforactual.ui.generated.resources.session_choose_account_before_saving
import app.tandemforactual.ui.generated.resources.session_choose_category_before_saving
import app.tandemforactual.ui.generated.resources.session_choose_different_destination
import app.tandemforactual.ui.generated.resources.session_choose_existing_payee
import app.tandemforactual.ui.generated.resources.session_choose_open_account
import app.tandemforactual.ui.generated.resources.session_choose_transfer_destination
import app.tandemforactual.ui.generated.resources.session_choose_transfer_type
import app.tandemforactual.ui.generated.resources.session_edit_transaction_wrong_account
import app.tandemforactual.ui.generated.resources.session_transaction_edit_save_failed
import app.tandemforactual.ui.generated.resources.session_transaction_matches_actual
import app.tandemforactual.ui.generated.resources.session_transaction_no_changes
import app.tandemforactual.ui.generated.resources.session_transaction_open_failed
import app.tandemforactual.ui.generated.resources.session_transaction_stale_edit
import app.tandemforactual.ui.generated.resources.session_transaction_started_syncing
import kotlin.uuid.Uuid
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject

internal suspend fun TransactionController.updateTransaction(
    budgetId: String,
    transactionId: String,
    amountText: String,
    notes: String,
    originalAmountMinor: Long,
    transactionType: String,
    displaySettings: BudgetDisplaySettings? = null,
    accountId: String? = null,
    payeeId: String? = null,
    categoryId: String? = null,
    date: String? = null,
    updateDetails: Boolean = false,
    confirmedFutureDate: String? = null,
    removeSplit: Boolean = false,
    learnCategories: Boolean = false,
): Boolean {
    if (refuseTransactionWrite(uiText(Res.string.session_edit_transaction_wrong_account))) return false
    val enteredAmount = parseEditedTransactionAmount(amountText, displaySettings) ?: return false
    val dateValidation =
        if (updateDetails) {
            validateTransactionDate(date.orEmpty(), host.currentDateIso(), confirmedFutureDate)
        } else {
            null
        }
    if (dateValidation != null && dateValidation.status != TransactionDateValidationStatus.VALID) {
        host.reportTransactionWriteMessage(transactionDateValidationMessage(dateValidation))
        return false
    }
    val localRepository = host.repository.takeUnless { host.storageSwappedSinceAsked() }
    if (localRepository == null) {
        host.reportTransactionWriteMessage(uiText(Res.string.session_budget_data_unavailable))
        return false
    }
    val editBase = readTransactionEditBase(localRepository, budgetId, transactionId, removeSplit) ?: return false
    val created = localRepository.createdIdsAmong(listOf(accountId, payeeId, categoryId))
    val requestedAccountId = if (updateDetails) created.real(accountId?.takeIf(String::isNotBlank)) else null
    val requestedPayeeId = created.real(payeeId)
    if (!validateEditedTransactionAccount(updateDetails, requestedAccountId)) return false
    if (!validateEditedTransactionPayee(updateDetails, requestedPayeeId, transactionType, requestedAccountId)) return false
    val requestedCategoryId =
        created
            .real(categoryId)
            .takeIf { transactionTakesCategory(requestedAccountId, requestedPayeeId, host.accountRecords, host.payeeRecords) }
    if (!validateEditedTransactionCategory(updateDetails, requestedCategoryId)) return false
    val wasTransfer = editBase.current.transfer == true || isTransferRecord(editBase.base, host.payeeRecords)
    val signedAmount = signedEditAmount(transactionType, enteredAmount, editBase.savedAmount(originalAmountMinor), wasTransfer)
    val details = editDetails(updateDetails, requestedAccountId, requestedPayeeId, requestedCategoryId, dateValidation?.date)
    val patch = buildTransactionEditPatch(editBase.base, signedAmount, editBase.current.amountMinor, notes, details, removeSplit)
    if (patch.isEmpty()) return resolveNoOpTransactionEdit(localRepository, budgetId, editBase)
    return saveTransactionEdit(localRepository, budgetId, transactionId, editBase, patch, removeSplit, learnCategories)
}

/**
 * Whether a form save teaches Actual a category. An unsent entry that only had its category set in bulk, or came from
 * elsewhere, teaches nothing until the form itself gives it one; one already marked as typed stays marked.
 */
private fun TransactionEditBase.teachesFromThisSave(patch: JsonObject): Boolean =
    queuedCreate == null || queuedCreate.patchJson.teachesCategories() || CATEGORY_FIELD in patch || SUBTRANSACTIONS_FIELD in patch

private class TransactionEditBase(
    val pendingForRecord: List<OutboxOperationEntity>,
    val current: BudgetRecordEntity,
    val queuedCreate: OutboxOperationEntity?,
    val revision: String?,
    val baseJson: String,
    val base: JsonObject,
) {
    val editingLocalCreate get() = queuedCreate != null

    /** An unsent transaction's direction is the one saved, whatever the screen still shows. */
    fun savedAmount(shown: Long): Long = if (editingLocalCreate) current.amountMinor ?: shown else shown
}

private suspend fun TransactionController.readTransactionEditBase(
    localRepository: LocalBudgetRepository,
    budgetId: String,
    transactionId: String,
    removeSplit: Boolean,
): TransactionEditBase? {
    val pendingForRecord = localRepository.readPendingWritesFor(budgetId, TRANSACTION_RECORD, listOf(transactionId))
    val blockingWrite = pendingForRecord.firstOrNull { it.status in setOf(SENDING_STATUS, UNCERTAIN_STATUS, CONFLICT_STATUS) }
    if (blockingWrite != null) {
        host.reportTransactionWriteMessage(blockedTransactionEditMessage(blockingWrite.status))
        return null
    }
    val current = localRepository.findRecord(budgetId, TRANSACTION_RECORD, transactionId)
    val queuedCreate = queuedTransactionCreateToEdit(pendingForRecord)
    val editingLocalCreate = queuedCreate != null
    val baseJson = if (editingLocalCreate) current?.localJson else current?.remoteJson
    val revision = if (editingLocalCreate) null else current?.remoteRevision
    if (current == null || baseJson == null || current.isStaleEditBase(editingLocalCreate, revision)) {
        host.reportTransactionWriteMessage(
            localRepository.staleOrPostedBillMessage(budgetId, transactionId, uiText(Res.string.session_transaction_stale_edit)),
        )
        return null
    }
    val partWrites = localRepository.readPendingWritesFor(budgetId, TRANSACTION_RECORD, current.syncedPartIds())
    val waitingIds = if (removeSplit) partWrites.waitingTransactionIds() else partWrites.waitingDeleteIds()
    if (current.hasWaitingPart(waitingIds)) {
        host.reportTransactionWriteMessage(pendingTransactionEditMessage())
        return null
    }
    val base = runCatching { Json.parseToJsonElement(baseJson).jsonObject }.getOrNull()
    if (base == null) {
        host.reportTransactionWriteMessage(uiText(Res.string.session_transaction_open_failed))
        return null
    }
    return TransactionEditBase(pendingForRecord, current, queuedCreate, revision, baseJson, base)
}

private fun TransactionController.parseEditedTransactionAmount(
    amountText: String,
    displaySettings: BudgetDisplaySettings?,
): Long? {
    val enteredAmount = parseAmountMinorUnits(amountText, displaySettings)
    if (enteredAmount == null) {
        host.reportTransactionWriteMessage(transactionAmountInputError(amountText, displaySettings))
        return null
    }
    if (enteredAmount < 0) {
        host.reportTransactionWriteMessage(uiText(Res.string.session_amount_positive))
        return null
    }
    if (enteredAmount > MAX_TRANSACTION_AMOUNT_MINOR_UNITS) {
        host.reportTransactionWriteMessage(
            uiText(Res.string.session_amount_largest, formatCurrency(MAX_TRANSACTION_AMOUNT_MINOR_UNITS, displaySettings)),
        )
        return null
    }
    return enteredAmount
}

private fun TransactionController.validateEditedTransactionAccount(
    updateDetails: Boolean,
    requestedAccountId: String?,
): Boolean {
    if (updateDetails && requestedAccountId == null) {
        host.reportTransactionWriteMessage(uiText(Res.string.session_choose_account_before_saving))
        return false
    }
    if (requestedAccountId != null) {
        val account = host.accountRecords.firstOrNull { it.recordId == requestedAccountId }
        val accountBody = account?.recordBody()
        if (account == null || accountBody?.booleanValue(CLOSED_FIELD) == true) {
            host.reportTransactionWriteMessage(uiText(Res.string.session_choose_open_account))
            return false
        }
    }
    return true
}

private fun TransactionController.validateEditedTransactionPayee(
    updateDetails: Boolean,
    payeeId: String?,
    transactionType: String,
    requestedAccountId: String?,
): Boolean {
    if (updateDetails && payeeId != null && host.payeeRecords.none { it.recordId == payeeId }) {
        host.reportTransactionWriteMessage(uiText(Res.string.session_choose_existing_payee))
        return false
    }
    val transferDestinationId =
        payeeId
            ?.let { id -> host.payeeRecords.firstOrNull { it.recordId == id } }
            ?.recordBody()
            ?.stringValue(TRANSFER_ACCT_COLUMN)
    if (updateDetails && transactionType == TRANSFER && transferDestinationId.isNullOrBlank()) {
        host.reportTransactionWriteMessage(uiText(Res.string.session_choose_transfer_destination))
        return false
    }
    if (updateDetails && transactionType == TRANSFER && transferDestinationId == requestedAccountId) {
        host.reportTransactionWriteMessage(uiText(Res.string.session_choose_different_destination))
        return false
    }
    if (updateDetails && transactionType != TRANSFER && !transferDestinationId.isNullOrBlank()) {
        host.reportTransactionWriteMessage(uiText(Res.string.session_choose_transfer_type))
        return false
    }
    return true
}

private fun TransactionController.validateEditedTransactionCategory(
    updateDetails: Boolean,
    requestedCategoryId: String?,
): Boolean {
    if (updateDetails && requestedCategoryId != null && host.categoryRecords.none { it.recordId == requestedCategoryId }) {
        host.reportTransactionWriteMessage(uiText(Res.string.session_choose_category_before_saving))
        return false
    }
    return true
}

/**
 * The signed amount to save. An existing transfer keeps its direction; one at zero, or anything changed into a transfer, sends money
 * from this account to the chosen one, as a new transfer does.
 */
internal fun signedEditAmount(
    transactionType: String,
    enteredAmount: Long,
    originalAmountMinor: Long,
    wasTransfer: Boolean,
): Long =
    when (transactionType) {
        INCOME -> enteredAmount
        TRANSFER -> if (wasTransfer && originalAmountMinor > 0L) enteredAmount else -enteredAmount
        else -> -enteredAmount
    }

private suspend fun TransactionController.resolveNoOpTransactionEdit(
    localRepository: LocalBudgetRepository,
    budgetId: String,
    editBase: TransactionEditBase,
): Boolean {
    val queuedEditId = queuedTransactionEditToDiscardForNoOp(editBase.pendingForRecord, editBase.editingLocalCreate)
    if (queuedEditId == null) {
        host.reportTransactionWriteMessage(uiText(Res.string.session_transaction_no_changes))
        return false
    }
    return recoverExpected(
        {
            localRepository.discardWrite(queuedEditId)
            host.loadLocalRecords(budgetId)
            confirmTransactionSaved(budgetId, uiText(Res.string.session_transaction_matches_actual), InlineMessageKind.INFO)
            true
        },
        {
            host.reportTransactionWriteMessage(uiText(Res.string.session_transaction_started_syncing))
            host.loadLocalRecords(budgetId)
            false
        },
    )
}

private suspend fun TransactionController.saveTransactionEdit(
    localRepository: LocalBudgetRepository,
    budgetId: String,
    transactionId: String,
    editBase: TransactionEditBase,
    patch: JsonObject,
    removeSplit: Boolean,
    learnCategories: Boolean,
): Boolean =
    savingTransaction(
        {
            run {
                val editingLocalCreate = editBase.editingLocalCreate
                val optimistic =
                    JsonObject(
                        editBase.base + patch +
                            if (removeSplit) mapOf(IS_PARENT_FIELD to JsonPrimitive(false)) else emptyMap(),
                    )
                val operationId = Uuid.random().toString()
                val teaches = learnCategories && editBase.teachesFromThisSave(patch)
                localRepository.enqueueWrite(
                    LocalWriteRequest(
                        operationId = operationId,
                        idempotencyKey = operationId,
                        budgetId = budgetId,
                        recordType = TRANSACTION_RECORD,
                        recordId = transactionId,
                        action = if (editingLocalCreate) LocalWriteAction.CREATE else LocalWriteAction.UPDATE,
                        baseRevision = editBase.revision,
                        baseSnapshotJson = if (editingLocalCreate) null else editBase.baseJson,
                        patchJson = (editBase.queuedCreate?.editedCreatePatch(patch) ?: patch).toString(),
                        optimisticJson = optimistic.toString(),
                        createdAtEpochMs = host.nowEpochMillis(),
                        optimisticProjection = optimistic.toProjection(),
                    ).let { if (teaches) it.teachingCategories() else it },
                )
                host.reportTransactionWriteMessage(null)
                host.loadLocalRecords(budgetId)
                true
            }
        },
        { error ->
            if (error is LocalOperationConflictException) {
                host.reportTransactionWriteMessage(conflictMessage(error))
            } else {
                host.reportTransactionWriteMessage(
                    localStorageFailureMessage(error, uiText(Res.string.session_transaction_edit_save_failed)),
                )
            }
            host.loadLocalRecords(budgetId)
            false
        },
    )

private fun editDetails(
    updateDetails: Boolean,
    requestedAccountId: String?,
    payeeId: String?,
    requestedCategoryId: String?,
    requestedDate: String?,
): TransactionEditDetails? =
    if (updateDetails) {
        TransactionEditDetails(
            accountId = checkNotNull(requestedAccountId),
            payeeId = payeeId,
            categoryId = requestedCategoryId,
            date = checkNotNull(requestedDate),
        )
    } else {
        null
    }
