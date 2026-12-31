package app.tandemforactual.ui.app.shell

import app.tandemforactual.ui.core.INCOME
import app.tandemforactual.ui.core.TRANSFER
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.budget.requestBudgetOrderFlush
import app.tandemforactual.ui.core.session.planning.removeDraftPhoto
import app.tandemforactual.ui.core.session.planning.saveReceiptPhoto
import app.tandemforactual.ui.core.session.transactions.SplitEdit
import app.tandemforactual.ui.core.session.transactions.createTransaction
import app.tandemforactual.ui.core.session.transactions.deleteTransactionsWithUndo
import app.tandemforactual.ui.core.session.transactions.draftSaved
import app.tandemforactual.ui.core.session.transactions.signedEditAmount
import app.tandemforactual.ui.core.session.transactions.updateSplit
import app.tandemforactual.ui.core.session.transactions.updateTransaction
import app.tandemforactual.ui.core.session.transactions.usableDraftId
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.ensureSubmissionId
import app.tandemforactual.ui.core.state.formatAmount
import app.tandemforactual.ui.core.state.newParts
import app.tandemforactual.ui.core.state.parseAmountMinorUnits
import app.tandemforactual.ui.core.state.recordName
import app.tandemforactual.ui.core.state.restoreTransactionFormBaseline
import app.tandemforactual.ui.core.state.startAnotherTransaction
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.feedback.TandemHaptics
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_split_account_date_in_actual
import app.tandemforactual.ui.generated.resources.transactions_receipt_photo_not_kept
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** Sync and transaction actions the budget screens call. */
internal class BudgetActions(
    private val state: AppState,
    private val mobileSession: TandemMobileSession,
    private val navigation: AppNavigation,
    private val coroutineScope: CoroutineScope,
    private val haptics: TandemHaptics,
) {
    fun syncNow() {
        // Send reorders held on the device instead of waiting for the next periodic flush.
        mobileSession.budgetQueue.requestBudgetOrderFlush()
        if (!mobileSession.isSyncing && state.selectedBudgetId.isNotBlank()) {
            coroutineScope.launch {
                mobileSession.synchronize(
                    state.selectedBudgetId,
                    state.encryptedPassword.takeIf { it.isNotBlank() },
                )
            }
        }
    }

    /**
     * The form's payee. One added from the form has a device id until Actual creates it, and the budget's records then
     * replace it, so a payee that's no longer listed is found again by the name the form shows.
     */
    private fun formPayeeId(): String? {
        val id = state.newTransactionPayeeId.takeIf(String::isNotBlank) ?: return null
        if (mobileSession.payeeRecords.any { it.recordId == id }) return id
        return mobileSession.payeeRecords
            .firstOrNull { it.recordName()?.equals(state.transactionPayee.trim(), ignoreCase = true) == true }
            ?.recordId ?: id
    }

    fun saveTransaction(
        confirmedFutureDate: String?,
        onComplete: (Boolean) -> Unit,
    ) {
        val transactionId = state.selectedTransactionRecordId
        val originalAmount = state.selectedTransactionAmountMinor
        val convertingSplitToTransfer = state.transactionType == TRANSFER && state.selectedTransactionSplit != null
        if (convertingSplitToTransfer &&
            (state.newTransactionAccountId != state.selectedTransactionAccountId || state.transactionDate != state.selectedTransactionDate)
        ) {
            mobileSession.reportTransactionWriteMessage(uiText(Res.string.session_split_account_date_in_actual))
            return onComplete(false)
        }
        if (state.transactionType != TRANSFER && (state.transactionSplit != null || state.selectedTransactionSplit != null)) {
            return saveSplit(onComplete)
        }
        val canWrite = !state.readOnlyMode && !mobileSession.isSavingTransaction
        if (canWrite && transactionId.isNotBlank() && originalAmount != null) {
            val before = state.savedCategoryEntries(mobileSession)
            val after = state.formCategoryEntries(mobileSession, state.selectedIsIncomingTransfer(mobileSession))
            launchSave {
                val notice = CategorySaveNotice.prepare(state.selectedBudgetId, mobileSession, before, after)
                val saved =
                    mobileSession.transactions.updateTransaction(
                        budgetId = state.selectedBudgetId,
                        transactionId = transactionId,
                        amountText = state.transactionAmount,
                        notes = state.transactionNotes,
                        accountId = state.newTransactionAccountId,
                        payeeId = formPayeeId(),
                        categoryId = state.newTransactionCategoryId.takeIf(String::isNotBlank),
                        date = state.transactionDate,
                        originalAmountMinor = originalAmount,
                        transactionType = state.transactionType,
                        displaySettings = state.budgetDisplaySettings,
                        updateDetails = true,
                        confirmedFutureDate = confirmedFutureDate,
                        removeSplit = convertingSplitToTransfer,
                        learnCategories = true,
                    )
                haptics.performResult(saved)
                if (saved) {
                    if (convertingSplitToTransfer) {
                        state.transactionSplit = null
                        state.selectedTransactionSplit = null
                    }
                    rememberSavedTransaction(originalAmount)
                    notice?.show(state, mobileSession)
                }
                onComplete(saved)
            }
        } else {
            onComplete(false)
        }
    }

    /**
     * Saves a split's lines with its amount, payee and notes in one edit, or turns it back into one transaction when the
     * split was removed. A split's account and date are changed in Actual.
     */
    private fun saveSplit(onComplete: (Boolean) -> Unit) {
        val originalAmount = state.selectedTransactionAmountMinor
        val amount = state.parseAmountMinorUnits(state.transactionAmount)
        val writeBlocked = state.readOnlyMode || mobileSession.isSavingTransaction
        if (writeBlocked || originalAmount == null || amount == null) return onComplete(false)
        if (state.newTransactionAccountId != state.selectedTransactionAccountId || state.transactionDate != state.selectedTransactionDate) {
            mobileSession.reportTransactionWriteMessage(uiText(Res.string.session_split_account_date_in_actual))
            return onComplete(false)
        }
        val income = state.transactionType == INCOME
        val edit =
            SplitEdit(
                parentId = state.selectedTransactionRecordId,
                lines = state.transactionSplit?.editedLines(state::parseAmountMinorUnits, income).orEmpty(),
                amountMinor = if (income) amount else -amount,
                notes = state.transactionNotes,
                payeeId = formPayeeId(),
                unsplitCategoryId = state.newTransactionCategoryId.takeIf(String::isNotBlank),
            )
        val before = state.savedCategoryEntries(mobileSession)
        val after = state.formCategoryEntries(mobileSession)
        launchSave {
            val notice = CategorySaveNotice.prepare(state.selectedBudgetId, mobileSession, before, after)
            val saved = mobileSession.transactions.updateSplit(state.selectedBudgetId, edit, learnCategories = true)
            haptics.performResult(saved)
            if (saved) {
                rememberSavedTransaction(originalAmount)
                state.selectedTransactionSplit = state.transactionSplit
                notice?.show(state, mobileSession)
            }
            onComplete(saved)
        }
    }

    /** Blocks another save from the moment this one is asked for, not only once its write starts. */
    private fun launchSave(save: suspend () -> Unit) {
        mobileSession.markSavingTransaction(true)
        coroutineScope
            .launch { save() }
            .invokeOnCompletion { mobileSession.markSavingTransaction(false) }
    }

    private fun rememberSavedTransaction(originalAmount: Long) {
        if (!state.formTakesCategory(mobileSession)) {
            state.transactionCategory = ""
            state.newTransactionCategoryId = ""
        }
        val amount = state.parseAmountMinorUnits(state.transactionAmount) ?: kotlin.math.abs(originalAmount)
        state.selectedTransactionAmountMinor =
            signedEditAmount(
                transactionType = state.transactionType,
                enteredAmount = amount,
                originalAmountMinor = originalAmount,
                wasTransfer = state.selectedWasTransfer(mobileSession),
            )
        state.selectedTransactionIsTransfer = state.transactionType == TRANSFER
        state.selectedTransactionNotes = state.transactionNotes
        state.selectedTransactionAccountId = state.newTransactionAccountId
        state.selectedTransactionPayeeId = state.newTransactionPayeeId
        state.selectedTransactionCategoryId = state.newTransactionCategoryId
        state.selectedTransactionDate = state.transactionDate
        state.selectedTransactionAccountName = state.transactionAccount
        state.selectedTransactionPayeeName = state.transactionPayee
        state.selectedTransactionCategoryName = state.transactionCategory
    }

    fun deleteTransaction(onComplete: (Boolean) -> Unit) {
        val transactionId = state.selectedTransactionRecordId
        if (!state.readOnlyMode && transactionId.isNotBlank() && !mobileSession.isSavingTransaction) {
            launchSave {
                onComplete(mobileSession.transactions.deleteTransactionsWithUndo(state.selectedBudgetId, setOf(transactionId)))
            }
        } else {
            onComplete(false)
        }
    }

    /** The id this draft saves under: kept for a retry or a restore, new once a try was turned down. */
    private suspend fun draftId(): String {
        val kept = state.ensureSubmissionId()
        state.newTransactionSubmissionId = mobileSession.transactions.usableDraftId(state.selectedBudgetId, kept)
        return state.newTransactionSubmissionId
    }

    private suspend fun writeDraft(
        signedAmountText: String,
        confirmedFutureDate: String?,
        transactionId: String,
    ): Boolean =
        mobileSession.transactions.createTransaction(
            budgetId = state.selectedBudgetId,
            accountId = state.newTransactionAccountId,
            payeeId = formPayeeId(),
            categoryId = state.newTransactionCategoryId.takeIf(String::isNotBlank),
            amountText = signedAmountText,
            dateText = state.transactionDate,
            notes = state.transactionNotes,
            encryptionPassword = state.encryptedPassword.takeIf { it.isNotBlank() },
            displaySettings = state.budgetDisplaySettings,
            isTransfer = state.transactionType == TRANSFER,
            confirmedFutureDate = confirmedFutureDate,
            splitLines =
                state.transactionSplit
                    ?.takeIf { state.transactionType != TRANSFER }
                    ?.newParts(state::parseAmountMinorUnits, income = state.transactionType == INCOME),
            rulesSetCategory = !state.keepCategoryOverRules,
            learnCategories = true,
            transactionId = transactionId,
            operationId = transactionId,
            replacesOperationId = state.replacesOperationId.takeIf(String::isNotBlank),
        )

    /** Stores the photo with the entry and drops the draft copy once it is there; otherwise says it wasn't kept. */
    private suspend fun keepReceiptPhoto(
        transactionId: String,
        photo: ByteArray,
    ) {
        val budgetId = state.selectedBudgetId
        if (mobileSession.saveReceiptPhoto(budgetId, listOf(transactionId), photo)) {
            mobileSession.removeDraftPhoto(budgetId, transactionId)
        } else {
            val message = uiText(Res.string.transactions_receipt_photo_not_kept)
            mobileSession.transactions.showSaveNotice(budgetId, null, message, InlineMessageKind.WARNING, null)
        }
    }

    /** Adds the form's transaction; [addAnother] clears the form for the next one, keeping its account and date. */
    fun createTransaction(
        confirmedFutureDate: String?,
        addAnother: Boolean,
    ) {
        if (!state.readOnlyMode && !mobileSession.isSavingTransaction) {
            val enteredAmount = state.parseAmountMinorUnits(state.transactionAmount)
            val signedAmountText =
                enteredAmount?.let { amount ->
                    val unsignedAmount = kotlin.math.abs(amount)
                    state.formatAmount(if (state.transactionType == INCOME) unsignedAmount else -unsignedAmount)
                } ?: state.transactionAmount
            val after = state.formCategoryEntries(mobileSession)
            val receiptPhoto = state.transactionReceiptPhoto
            launchSave {
                val transactionId = draftId()
                val accountChange =
                    enteredAmount?.let { amount ->
                        val unsigned = kotlin.math.abs(amount)
                        state.newTransactionAccountId to if (state.transactionType == INCOME) unsigned else -unsigned
                    }
                val notice = CategorySaveNotice.prepare(state.selectedBudgetId, mobileSession, emptyList(), after, accountChange)
                val alreadyWritten = mobileSession.transactions.draftSaved(state.selectedBudgetId, transactionId) == true
                val settle = SavedDraftSettle(state, mobileSession)
                val created =
                    if (alreadyWritten) {
                        settle.settle(signedAmountText, formPayeeId(), confirmedFutureDate)
                    } else {
                        writeDraft(signedAmountText, confirmedFutureDate, transactionId)
                    }
                haptics.performResult(created)
                if (created) {
                    navigation.leaveReplacedEntry()
                    receiptPhoto?.let { keepReceiptPhoto(transactionId, it) }
                    state.lastTransactionAccountId = state.newTransactionAccountId
                    if (addAnother) {
                        startAnotherTransaction(state)
                    } else {
                        restoreTransactionFormBaseline(state, AppRoute.NEW_TRANSACTION)
                        navigation.back()
                    }
                    if (!alreadyWritten) notice?.show(state, mobileSession)
                    settle.closingMessage?.let {
                        mobileSession.transactions.showSaveNotice(state.selectedBudgetId, null, uiText(it), InlineMessageKind.INFO, null)
                    }
                }
            }
        }
    }
}
