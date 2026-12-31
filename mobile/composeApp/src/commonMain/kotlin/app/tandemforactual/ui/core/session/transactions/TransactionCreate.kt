package app.tandemforactual.ui.core.session.transactions

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.data.store.BudgetDisplaySettings
import app.tandemforactual.data.store.BudgetSyncSummary
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.LocalWriteRequest
import app.tandemforactual.data.store.createdIdsAmong
import app.tandemforactual.data.store.enqueueWrite
import app.tandemforactual.data.store.findCurrentWrite
import app.tandemforactual.data.store.teachingCategories
import app.tandemforactual.ui.core.CLOSED_FIELD
import app.tandemforactual.ui.core.COMMITTED_STATUS
import app.tandemforactual.ui.core.CONFLICT_STATUS
import app.tandemforactual.ui.core.MAX_TRANSACTION_AMOUNT_MINOR_UNITS
import app.tandemforactual.ui.core.QUEUED_STATUS
import app.tandemforactual.ui.core.REJECTED_STATUS
import app.tandemforactual.ui.core.SENDING_STATUS
import app.tandemforactual.ui.core.TRANSFER_ACCT_COLUMN
import app.tandemforactual.ui.core.UNCERTAIN_STATUS
import app.tandemforactual.ui.core.format.TransactionDateValidationStatus
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.formatCurrency
import app.tandemforactual.ui.core.format.parseAmountMinorUnits
import app.tandemforactual.ui.core.format.transactionAmountInputError
import app.tandemforactual.ui.core.format.transactionDateValidationMessage
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.format.validateTransactionDate
import app.tandemforactual.ui.core.session.BudgetReorderKind
import app.tandemforactual.ui.core.session.budget.hasPendingTransactionDependency
import app.tandemforactual.ui.core.session.storageSwappedSinceAsked
import app.tandemforactual.ui.core.session.stringValue
import app.tandemforactual.ui.core.state.NewSplitPart
import app.tandemforactual.ui.core.state.booleanValue
import app.tandemforactual.ui.core.state.isOffBudgetAccount
import app.tandemforactual.ui.core.state.recordBody
import app.tandemforactual.ui.core.state.transactionTakesCategory
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_add_transaction_wrong_account
import app.tandemforactual.ui.generated.resources.session_amount_above_zero
import app.tandemforactual.ui.generated.resources.session_amount_largest
import app.tandemforactual.ui.generated.resources.session_budget_data_unavailable
import app.tandemforactual.ui.generated.resources.session_choose_account_before_saving
import app.tandemforactual.ui.generated.resources.session_choose_category_before_saving
import app.tandemforactual.ui.generated.resources.session_choose_different_destination
import app.tandemforactual.ui.generated.resources.session_choose_existing_payee
import app.tandemforactual.ui.generated.resources.session_choose_open_account
import app.tandemforactual.ui.generated.resources.session_choose_transfer_destination
import app.tandemforactual.ui.generated.resources.session_choose_transfer_type
import app.tandemforactual.ui.generated.resources.session_transaction_add_rejected
import app.tandemforactual.ui.generated.resources.session_transaction_added
import app.tandemforactual.ui.generated.resources.session_transaction_already_in_actual
import app.tandemforactual.ui.generated.resources.session_transaction_save_unconfirmed
import app.tandemforactual.ui.generated.resources.session_transaction_saved_waiting
import app.tandemforactual.ui.generated.resources.session_transaction_saved_waiting_long
import kotlin.uuid.Uuid

internal suspend fun TransactionController.createTransaction(
    budgetId: String,
    accountId: String,
    payeeId: String?,
    categoryId: String?,
    amountText: String,
    dateText: String,
    notes: String,
    encryptionPassword: String?,
    displaySettings: BudgetDisplaySettings? = null,
    isTransfer: Boolean = false,
    confirmedFutureDate: String? = null,
    splitLines: List<NewSplitPart>? = null,
    rulesSetCategory: Boolean = false,
    learnCategories: Boolean = false,
    transactionId: String = Uuid.random().toString(),
    operationId: String = Uuid.random().toString(),
    replacesOperationId: String? = null,
    /** Returns only once the send has answered, for a caller whose next step depends on the entry being in. */
    waitsForSend: Boolean = false,
): Boolean {
    if (refuseTransactionWrite(uiText(Res.string.session_add_transaction_wrong_account))) return false
    val amount = parseNewTransactionAmount(amountText, displaySettings) ?: return false
    val date = validNewTransactionDate(dateText, confirmedFutureDate) ?: return false
    val localRepository = host.repository.takeUnless { host.storageSwappedSinceAsked() }
    val coordinator = host.syncCoordinator
    if (localRepository == null || coordinator == null) {
        host.reportTransactionWriteMessage(uiText(Res.string.session_budget_data_unavailable))
        return false
    }
    val created = localRepository.createdIdsAmong(newTransactionIds(accountId, payeeId, categoryId, splitLines))
    val realPayeeId = created.real(payeeId)
    val target =
        validatedNewTransactionTarget(
            budgetId,
            created.realId(accountId),
            realPayeeId,
            created.real(categoryId),
            isTransfer,
            splitLines?.withRealIds(created),
        ) ?: return false
    val prepared =
        prepareNewTransactionWriteRequest(budgetId, transactionId, operationId, target, amount, date, realPayeeId, notes, rulesSetCategory)
    val taught = if (learnCategories) prepared.teachingCategories() else prepared
    val writeRequest = taught.copy(replacesRejectedOperationId = replacesOperationId)
    return saveNewTransaction(localRepository, budgetId, encryptionPassword, writeRequest, waitsForSend)
}

private suspend fun TransactionController.saveNewTransaction(
    localRepository: LocalBudgetRepository,
    budgetId: String,
    encryptionPassword: String?,
    writeRequest: LocalWriteRequest,
    waitsForSend: Boolean,
): Boolean =
    savingTransaction(
        {
            localRepository.enqueueWrite(writeRequest)
            val sendable = !host.budgetQueue.hasPendingTransactionDependency(budgetId)
            val summary = if (waitsForSend && sendable) host.synchronize(budgetId, encryptionPassword) else null
            val status = localRepository.findCurrentWrite(writeRequest.operationId)?.status
            val notice = reportNewTransactionSave(budgetId, status, summary)
            host.loadLocalRecords(budgetId)
            if (!waitsForSend) {
                noticeDue += writeRequest.operationId
                if (sendable) sendNewTransaction(localRepository, budgetId, encryptionPassword, writeRequest.operationId, notice)
            }
            status in setOf(COMMITTED_STATUS, QUEUED_STATUS)
        },
        { error ->
            host.reportTransactionWriteMessage(newTransactionStoreFailure(error))
            host.loadLocalRecords(budgetId)
            false
        },
    )

private fun TransactionController.validatedNewTransactionTarget(
    budgetId: String,
    accountId: String,
    payeeId: String?,
    categoryId: String?,
    isTransfer: Boolean,
    splitLines: List<NewSplitPart>?,
): ValidatedNewTransactionTarget? {
    val account = newTransactionAccount(accountId) ?: return null
    val offBudget = account.recordBody().isOffBudgetAccount()
    val requestedCategoryId =
        categoryId.takeIf { transactionTakesCategory(accountId, payeeId, host.accountRecords, host.payeeRecords) }
    val requestedSplitLines =
        splitLines.takeUnless { isTransfer }?.map { if (offBudget) it.copy(categoryId = "") else it }
    if (
        !validNewTransactionTarget(
            budgetId,
            account,
            payeeId,
            requestedCategoryId,
            isTransfer,
            requestedSplitLines,
        )
    ) {
        return null
    }
    return ValidatedNewTransactionTarget(account, requestedCategoryId, requestedSplitLines)
}

/** Validates the account, payee, applicable category, and split categories. */
private fun TransactionController.validNewTransactionTarget(
    budgetId: String,
    account: BudgetRecordEntity,
    payeeId: String?,
    categoryId: String?,
    isTransfer: Boolean,
    splitLines: List<NewSplitPart>?,
): Boolean {
    if (!validateNewTransactionPayee(account.recordId, payeeId, isTransfer)) return false
    if (!validateNewTransactionCategory(budgetId, categoryId)) return false
    if (splitLines?.any { it.categoryId.isNotBlank() && !validateNewTransactionCategory(budgetId, it.categoryId) } == true) return false
    return true
}

private fun TransactionController.parseNewTransactionAmount(
    amountText: String,
    displaySettings: BudgetDisplaySettings?,
): Long? {
    val amount = parseAmountMinorUnits(amountText, displaySettings)
    if (amount == null) {
        host.reportTransactionWriteMessage(transactionAmountInputError(amountText, displaySettings))
        return null
    }
    if (amount == 0L) {
        host.reportTransactionWriteMessage(uiText(Res.string.session_amount_above_zero))
        return null
    }
    if (amount == Long.MIN_VALUE || kotlin.math.abs(amount) > MAX_TRANSACTION_AMOUNT_MINOR_UNITS) {
        host.reportTransactionWriteMessage(
            uiText(Res.string.session_amount_largest, formatCurrency(MAX_TRANSACTION_AMOUNT_MINOR_UNITS, displaySettings)),
        )
        return null
    }
    return amount
}

private fun TransactionController.validNewTransactionDate(
    dateText: String,
    confirmedFutureDate: String?,
): String? {
    val dateValidation = validateTransactionDate(dateText, host.currentDateIso(), confirmedFutureDate)
    if (dateValidation.status != TransactionDateValidationStatus.VALID) {
        host.reportTransactionWriteMessage(transactionDateValidationMessage(dateValidation))
        return null
    }
    return checkNotNull(dateValidation.date)
}

private fun TransactionController.newTransactionAccount(accountId: String): BudgetRecordEntity? {
    val account = host.accountRecords.firstOrNull { it.recordId == accountId }
    if (account == null) {
        host.reportTransactionWriteMessage(uiText(Res.string.session_choose_account_before_saving))
        return null
    }
    if (account.recordBody()?.booleanValue(CLOSED_FIELD) == true) {
        host.reportTransactionWriteMessage(uiText(Res.string.session_choose_open_account))
        return null
    }
    return account
}

private fun TransactionController.validateNewTransactionPayee(
    accountId: String,
    payeeId: String?,
    isTransfer: Boolean,
): Boolean {
    if (payeeId != null && host.payeeRecords.none { it.recordId == payeeId }) {
        host.reportTransactionWriteMessage(uiText(Res.string.session_choose_existing_payee))
        return false
    }
    val transferDestinationId =
        payeeId
            ?.let { id -> host.payeeRecords.firstOrNull { it.recordId == id } }
            ?.recordBody()
            ?.stringValue(TRANSFER_ACCT_COLUMN)
    if (isTransfer && transferDestinationId.isNullOrBlank()) {
        host.reportTransactionWriteMessage(uiText(Res.string.session_choose_transfer_destination))
        return false
    }
    if (isTransfer && transferDestinationId == accountId) {
        host.reportTransactionWriteMessage(uiText(Res.string.session_choose_different_destination))
        return false
    }
    if (!isTransfer && !transferDestinationId.isNullOrBlank()) {
        host.reportTransactionWriteMessage(uiText(Res.string.session_choose_transfer_type))
        return false
    }
    return true
}

private fun TransactionController.validateNewTransactionCategory(
    budgetId: String,
    categoryId: String?,
): Boolean {
    val categoryIsPending =
        categoryId != null &&
            host.budgetQueue.budgetReorderQueue.moves.any {
                it.budgetId == budgetId &&
                    it.itemId == categoryId &&
                    it.kind in setOf(BudgetReorderKind.CREATE_CATEGORY, BudgetReorderKind.REFRESH_CATEGORY_CREATE)
            }
    if (categoryId != null && host.categoryRecords.none { it.recordId == categoryId } && !categoryIsPending) {
        host.reportTransactionWriteMessage(uiText(Res.string.session_choose_category_before_saving))
        return false
    }
    return true
}

/** A saved transaction is confirmed in a notice, never in the form's error banner; anything else stays on the form. */
private fun TransactionController.reportNewTransactionSave(
    budgetId: String,
    status: String?,
    summary: BudgetSyncSummary?,
): Long? =
    when (status) {
        COMMITTED_STATUS -> {
            confirmTransactionSaved(budgetId, uiText(Res.string.session_transaction_added), InlineMessageKind.SUCCESS)
        }

        QUEUED_STATUS -> {
            confirmTransactionSaved(budgetId, uiText(Res.string.session_transaction_saved_waiting), InlineMessageKind.INFO)
        }

        else -> {
            host.reportTransactionWriteMessage(newTransactionSaveMessage(status, summary))
            null
        }
    }

internal fun newTransactionSaveMessage(
    status: String?,
    summary: BudgetSyncSummary?,
): UiText =
    when (status) {
        CONFLICT_STATUS -> {
            uiText(Res.string.session_transaction_already_in_actual)
        }

        UNCERTAIN_STATUS, SENDING_STATUS -> {
            uiText(Res.string.session_transaction_save_unconfirmed)
        }

        REJECTED_STATUS -> {
            uiText(Res.string.session_transaction_add_rejected)
        }

        else -> {
            if (summary == null) {
                uiText(Res.string.session_transaction_save_unconfirmed)
            } else {
                uiText(Res.string.session_transaction_saved_waiting_long)
            }
        }
    }
