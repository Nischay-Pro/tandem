package app.tandemforactual.ui.app.shell

import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.budget.requestBudgetOrderFlush
import app.tandemforactual.ui.core.session.conflicts.ConflictController
import app.tandemforactual.ui.core.session.planning.saveReceiptPhoto
import app.tandemforactual.ui.core.session.transactions.SplitEdit
import app.tandemforactual.ui.core.session.transactions.createTransaction
import app.tandemforactual.ui.core.session.transactions.deleteTransactionsWithUndo
import app.tandemforactual.ui.core.session.transactions.signedEditAmount
import app.tandemforactual.ui.core.session.transactions.updateSplit
import app.tandemforactual.ui.core.session.transactions.updateTransaction
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.formatAmount
import app.tandemforactual.ui.core.state.parseAmountMinorUnits
import app.tandemforactual.ui.core.state.recordName
import app.tandemforactual.ui.core.state.restoreTransactionFormBaseline
import app.tandemforactual.ui.core.state.startAnotherTransaction
import app.tandemforactual.ui.design.feedback.TandemHaptics
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_split_account_date_in_actual
import kotlin.uuid.Uuid
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** Sync, transaction and pending-write actions the budget screens call. */
internal class BudgetActions(
    private val state: AppState,
    private val mobileSession: TandemMobileSession,
    private val navigation: AppNavigation,
    private val coroutineScope: CoroutineScope,
    private val haptics: TandemHaptics,
) {
    private val encryptionPassword get() = state.encryptedPassword.takeIf { it.isNotBlank() }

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
        val convertingSplitToTransfer = state.transactionType == "Transfer" && state.selectedTransactionSplit != null
        if (convertingSplitToTransfer &&
            (state.newTransactionAccountId != state.selectedTransactionAccountId || state.transactionDate != state.selectedTransactionDate)
        ) {
            mobileSession.reportTransactionWriteMessage(uiText(Res.string.session_split_account_date_in_actual))
            return onComplete(false)
        }
        if (state.transactionType != "Transfer" && (state.transactionSplit != null || state.selectedTransactionSplit != null)) {
            return saveSplit(onComplete)
        }
        if (!state.readOnlyMode && transactionId.isNotBlank() && originalAmount != null && !mobileSession.isSavingTransaction) {
            val before = state.savedCategoryEntries(mobileSession)
            val after = state.formCategoryEntries(mobileSession)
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
        if (state.readOnlyMode || originalAmount == null || amount == null || mobileSession.isSavingTransaction) return onComplete(false)
        if (state.newTransactionAccountId != state.selectedTransactionAccountId || state.transactionDate != state.selectedTransactionDate) {
            mobileSession.reportTransactionWriteMessage(uiText(Res.string.session_split_account_date_in_actual))
            return onComplete(false)
        }
        val income = state.transactionType == "Income"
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
            val saved = mobileSession.transactions.updateSplit(state.selectedBudgetId, edit)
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
        val amount = state.parseAmountMinorUnits(state.transactionAmount) ?: kotlin.math.abs(originalAmount)
        state.selectedTransactionAmountMinor =
            signedEditAmount(
                transactionType = state.transactionType,
                enteredAmount = amount,
                originalAmountMinor = originalAmount,
                wasTransfer = state.selectedTransactionIsTransfer,
            )
        state.selectedTransactionIsTransfer = state.transactionType == "Transfer"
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
                    state.formatAmount(if (state.transactionType == "Income") unsignedAmount else -unsignedAmount)
                } ?: state.transactionAmount
            val after = state.formCategoryEntries(mobileSession)
            val receiptPhoto = state.transactionReceiptPhoto
            val transactionId = "tandem:${Uuid.random()}"
            launchSave {
                val accountChange =
                    enteredAmount?.let { amount ->
                        val unsigned = kotlin.math.abs(amount)
                        state.newTransactionAccountId to if (state.transactionType == "Income") unsigned else -unsigned
                    }
                val notice = CategorySaveNotice.prepare(state.selectedBudgetId, mobileSession, emptyList(), after, accountChange)
                val created =
                    mobileSession.transactions.createTransaction(
                        budgetId = state.selectedBudgetId,
                        accountId = state.newTransactionAccountId,
                        payeeId = formPayeeId(),
                        categoryId = state.newTransactionCategoryId.takeIf { it.isNotBlank() && state.transactionType != "Transfer" },
                        amountText = signedAmountText,
                        dateText = state.transactionDate,
                        notes = state.transactionNotes,
                        encryptionPassword = state.encryptedPassword.takeIf { it.isNotBlank() },
                        displaySettings = state.budgetDisplaySettings,
                        isTransfer = state.transactionType == "Transfer",
                        confirmedFutureDate = confirmedFutureDate,
                        splitLines =
                            state.transactionSplit
                                ?.takeIf { state.transactionType != "Transfer" }
                                ?.signedLines(state::parseAmountMinorUnits, income = state.transactionType == "Income"),
                        rulesSetCategory = !state.keepCategoryOverRules,
                        transactionId = transactionId,
                    )
                haptics.performResult(created)
                if (created) {
                    receiptPhoto?.let { mobileSession.saveReceiptPhoto(state.selectedBudgetId, listOf(transactionId), it) }
                    state.lastTransactionAccountId = state.newTransactionAccountId
                    if (addAnother) {
                        startAnotherTransaction(state)
                    } else {
                        restoreTransactionFormBaseline(state, AppRoute.NEW_TRANSACTION)
                        navigation.back()
                    }
                    notice?.show(state, mobileSession)
                }
            }
        }
    }

    fun resolveConflict(
        operationId: String,
        keepDeviceVersion: Boolean,
        reviewedRevision: String,
    ) {
        if (!mobileSession.isSavingTransaction) {
            launchPendingWriteAction {
                resolveConflict(
                    budgetId = state.selectedBudgetId,
                    operationId = operationId,
                    keepDeviceVersion = keepDeviceVersion,
                    encryptionPassword = encryptionPassword,
                    reviewedRevision = reviewedRevision,
                )
            }
        }
    }

    fun discardWrite(operationId: String) {
        launchPendingWriteAction { discardWrite(state.selectedBudgetId, operationId, encryptionPassword) }
    }

    fun retryUncertainWrite(operationId: String) {
        launchPendingWriteAction { retryUncertainWrite(state.selectedBudgetId, operationId, encryptionPassword) }
    }

    /** Ignores another retry, discard or conflict decision while one is still running. */
    private fun launchPendingWriteAction(action: suspend ConflictController.() -> Unit) {
        val conflicts = mobileSession.conflicts
        if (conflicts.writeInFlight) return
        conflicts.writeInFlight = true
        coroutineScope
            .launch { conflicts.action() }
            .invokeOnCompletion { conflicts.writeInFlight = false }
    }

    fun checkUncertainWriteStatus(operationId: String) {
        if (!mobileSession.isSyncing) {
            coroutineScope.launch {
                mobileSession.conflicts.checkUncertainWriteStatus(state.selectedBudgetId, operationId, encryptionPassword)
            }
        }
    }
}
