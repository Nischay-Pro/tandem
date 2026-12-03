package app.tandemforactual.ui.core.session.transactions

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.data.store.BudgetDisplaySettings
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.LocalOperationConflictException
import app.tandemforactual.data.store.LocalWriteAction
import app.tandemforactual.data.store.LocalWriteRequest
import app.tandemforactual.data.store.discardWrite
import app.tandemforactual.data.store.enqueueWrite
import app.tandemforactual.data.store.findRecord
import app.tandemforactual.data.store.readPendingWrites
import app.tandemforactual.ui.core.format.TransactionDateValidationStatus
import app.tandemforactual.ui.core.format.asUiText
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
import app.tandemforactual.ui.core.session.localStorageFailureMessage
import app.tandemforactual.ui.core.session.pendingTransactionEditMessage
import app.tandemforactual.ui.core.session.queuedTransactionCreateToEdit
import app.tandemforactual.ui.core.session.queuedTransactionEditToDiscardForNoOp
import app.tandemforactual.ui.core.session.stringValue
import app.tandemforactual.ui.core.session.toProjection
import app.tandemforactual.ui.core.session.transactions.TransactionController
import app.tandemforactual.ui.core.state.booleanValue
import app.tandemforactual.ui.core.state.isOffBudgetAccount
import app.tandemforactual.ui.core.state.recordBody
import app.tandemforactual.ui.design.inputs.MAX_TRANSACTION_AMOUNT_MINOR_UNITS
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
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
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
): Boolean {
    host.reportTransactionWriteMessage(null)
    if (host.refuseWriteInReadOnlyMode()) return false
    if (!host.isCurrentIdentityCacheOwner()) {
        host.reportTransactionWriteMessage(uiText(Res.string.session_edit_transaction_wrong_account))
        return false
    }
    val enteredAmount = parseEditedTransactionAmount(amountText, displaySettings) ?: return false
    val dateValidation =
        if (updateDetails) {
            validateTransactionDate(date.orEmpty(), host.currentDateIso(), confirmedFutureDate)
        } else {
            null
        }
    if (dateValidation != null && dateValidation.status != TransactionDateValidationStatus.VALID) {
        host.reportTransactionWriteMessage(transactionDateValidationMessage(dateValidation)?.asUiText())
        return false
    }
    val requestedDate = dateValidation?.date
    val localRepository = host.repository
    if (localRepository == null) {
        host.reportTransactionWriteMessage(uiText(Res.string.session_budget_data_unavailable))
        return false
    }
    val pendingForRecord =
        localRepository
            .readPendingWrites(budgetId)
            .filter { it.recordType == "transaction" && it.recordId == transactionId }
    val blockingWrite = pendingForRecord.firstOrNull { it.status in setOf("sending", "uncertain", "conflict") }
    if (blockingWrite != null) {
        host.reportTransactionWriteMessage(blockedTransactionEditMessage(blockingWrite.status))
        return false
    }
    val current = localRepository.findRecord(budgetId, "transaction", transactionId)
    val queuedCreate = queuedTransactionCreateToEdit(pendingForRecord)
    val editingLocalCreate = queuedCreate != null
    val baseJson = if (editingLocalCreate) current?.localJson else current?.remoteJson
    val revision = if (editingLocalCreate) null else current?.remoteRevision
    if (current == null || current.remoteDeleted || baseJson == null || (!editingLocalCreate && revision.isNullOrBlank())) {
        host.reportTransactionWriteMessage(uiText(Res.string.session_transaction_stale_edit))
        return false
    }
    val base = runCatching { Json.parseToJsonElement(baseJson).jsonObject }.getOrNull()
    if (base == null) {
        host.reportTransactionWriteMessage(uiText(Res.string.session_transaction_open_failed))
        return false
    }
    val requestedAccountId = if (updateDetails) accountId?.takeIf(String::isNotBlank) else null
    if (!validateEditedTransactionAccount(updateDetails, requestedAccountId)) return false
    if (!validateEditedTransactionPayee(updateDetails, payeeId, transactionType, requestedAccountId)) return false
    val requestedCategoryId = categoryId.takeUnless { transactionType == "Transfer" || isOffBudget(requestedAccountId) }
    if (updateDetails && requestedCategoryId != null && host.categoryRecords.none { it.recordId == requestedCategoryId }) {
        host.reportTransactionWriteMessage(uiText(Res.string.session_choose_category_before_saving))
        return false
    }
    val wasTransfer = (base["transferId"] as? JsonPrimitive)?.contentOrNull != null
    val signedAmount = signedEditAmount(transactionType, enteredAmount, originalAmountMinor, wasTransfer)
    val details = editDetails(updateDetails, requestedAccountId, payeeId, requestedCategoryId, requestedDate)
    val patch = buildTransactionEditPatch(base, signedAmount, current.amountMinor, notes, details, removeSplit)
    if (patch.isEmpty()) {
        return resolveNoOpTransactionEdit(localRepository, budgetId, pendingForRecord, editingLocalCreate)
    }
    return saveTransactionEdit(localRepository, budgetId, transactionId, base, patch, editingLocalCreate, revision, baseJson, removeSplit)
}

private fun TransactionController.parseEditedTransactionAmount(
    amountText: String,
    displaySettings: BudgetDisplaySettings?,
): Long? {
    val enteredAmount = parseAmountMinorUnits(amountText, displaySettings)
    if (enteredAmount == null) {
        host.reportTransactionWriteMessage(transactionAmountInputError(amountText, displaySettings).asUiText())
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

private fun TransactionController.isOffBudget(accountId: String?): Boolean =
    host.accountRecords
        .firstOrNull { it.recordId == accountId }
        ?.recordBody()
        .isOffBudgetAccount()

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
        if (account == null || accountBody?.booleanValue("closed") == true) {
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
            ?.stringValue("transfer_acct")
    if (updateDetails && transactionType == "Transfer" && transferDestinationId.isNullOrBlank()) {
        host.reportTransactionWriteMessage(uiText(Res.string.session_choose_transfer_destination))
        return false
    }
    if (updateDetails && transactionType == "Transfer" && transferDestinationId == requestedAccountId) {
        host.reportTransactionWriteMessage(uiText(Res.string.session_choose_different_destination))
        return false
    }
    if (updateDetails && transactionType != "Transfer" && !transferDestinationId.isNullOrBlank()) {
        host.reportTransactionWriteMessage(uiText(Res.string.session_choose_transfer_type))
        return false
    }
    return true
}

/**
 * The signed amount to save. An existing transfer keeps its direction; anything changed into a transfer sends money
 * from this account to the chosen one, as a new transfer does.
 */
internal fun signedEditAmount(
    transactionType: String,
    enteredAmount: Long,
    originalAmountMinor: Long,
    wasTransfer: Boolean,
): Long =
    when (transactionType) {
        "Income" -> enteredAmount
        "Transfer" -> if (wasTransfer && originalAmountMinor >= 0L) enteredAmount else -enteredAmount
        else -> -enteredAmount
    }

private suspend fun TransactionController.resolveNoOpTransactionEdit(
    localRepository: LocalBudgetRepository,
    budgetId: String,
    pendingForRecord: List<OutboxOperationEntity>,
    editingLocalCreate: Boolean,
): Boolean {
    val queuedEditId = queuedTransactionEditToDiscardForNoOp(pendingForRecord, editingLocalCreate)
    if (queuedEditId != null) {
        try {
            localRepository.discardWrite(queuedEditId)
            host.loadLocalRecords(budgetId)
            host.reportTransactionWriteMessage(uiText(Res.string.session_transaction_matches_actual))
            return true
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            host.reportTransactionWriteMessage(uiText(Res.string.session_transaction_started_syncing))
            host.loadLocalRecords(budgetId)
            return false
        }
    }
    host.reportTransactionWriteMessage(uiText(Res.string.session_transaction_no_changes))
    return false
}

private suspend fun TransactionController.saveTransactionEdit(
    localRepository: LocalBudgetRepository,
    budgetId: String,
    transactionId: String,
    base: JsonObject,
    patch: JsonObject,
    editingLocalCreate: Boolean,
    revision: String?,
    baseJson: String,
    removeSplit: Boolean,
): Boolean {
    host.markSavingTransaction(true)
    try {
        val patchJson = JsonObject(patch)
        val optimistic =
            JsonObject(
                base + patch +
                    if (removeSplit) mapOf("isParent" to JsonPrimitive(false)) else emptyMap(),
            )
        val operationId = Uuid.random().toString()
        localRepository.enqueueWrite(
            LocalWriteRequest(
                operationId = operationId,
                idempotencyKey = operationId,
                budgetId = budgetId,
                recordType = "transaction",
                recordId = transactionId,
                action = if (editingLocalCreate) LocalWriteAction.CREATE else LocalWriteAction.UPDATE,
                baseRevision = revision,
                baseSnapshotJson = if (editingLocalCreate) null else baseJson,
                patchJson = if (editingLocalCreate) optimistic.toString() else patchJson.toString(),
                optimisticJson = optimistic.toString(),
                createdAtEpochMs = host.nowEpochMillis(),
                optimisticProjection = optimistic.toProjection(),
            ),
        )
        host.reportTransactionWriteMessage(null)
        host.loadLocalRecords(budgetId)
        return true
    } catch (error: CancellationException) {
        throw error
    } catch (_: LocalOperationConflictException) {
        host.reportTransactionWriteMessage(pendingTransactionEditMessage())
        host.loadLocalRecords(budgetId)
        return false
    } catch (error: Exception) {
        host.reportTransactionWriteMessage(
            localStorageFailureMessage(
                error,
                uiText(Res.string.session_transaction_edit_save_failed),
            ),
        )
        host.loadLocalRecords(budgetId)
        return false
    } finally {
        host.markSavingTransaction(false)
    }
}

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
