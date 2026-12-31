package app.tandemforactual.ui.core.session

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppRouteEntry
import app.tandemforactual.ui.design.feedback.InlineMessageKind

internal data class SyncPresentationState(
    val isSyncing: Boolean = false,
    val error: UiText? = null,
    val errorCode: String? = null,
    val errorStatus: Int? = null,
    /** Set once the download is done and its transactions are being saved on this device. */
    val savingTransactions: Int? = null,
    /** The budget this sync is of. */
    val budgetId: String? = null,
    /** While the budget is still being opened, before anything is read or sent. */
    val opening: Boolean = false,
) {
    /** An earlier error of the same budget stays shown while its sync tries again. */
    fun begin(syncedBudgetId: String): SyncPresentationState =
        shownFor(syncedBudgetId).copy(isSyncing = true, savingTransactions = null, budgetId = syncedBudgetId, opening = false)

    /** This state on the screens of [shownBudgetId], without the error of any other budget. */
    fun shownFor(shownBudgetId: String): SyncPresentationState =
        if (budgetId == null || budgetId == shownBudgetId) {
            this
        } else {
            copy(error = null, errorCode = null, errorStatus = null, budgetId = null)
        }

    fun saving(transactions: Int): SyncPresentationState = copy(savingTransactions = transactions)

    fun succeeded(): SyncPresentationState = SyncPresentationState()

    fun failed(
        message: UiText,
        code: String? = null,
        status: Int? = null,
    ): SyncPresentationState = SyncPresentationState(error = message, errorCode = code, errorStatus = status, budgetId = budgetId)

    fun stopped(): SyncPresentationState = copy(isSyncing = false, savingTransactions = null)
}

/** Counts each time an encrypted budget's [storage] is opened or closed, or its server left, and each try at [leaving] it. */
internal data class StorageChanges(
    val storage: Int = 0,
    val leaving: Int = 0,
)

internal data class TransactionEditDetails(
    val accountId: String,
    val payeeId: String?,
    val categoryId: String?,
    val date: String,
)

internal data class ConflictResolutionFeedback(
    val operationId: String,
    val message: UiText,
    val saved: Boolean = false,
)

internal data class UndoNotice(
    val id: Long,
    val message: UiText,
    val budgetId: String,
    val transactionIds: Set<String>,
    /** The new-transaction write each delete discarded, by transaction id, so Undo restores exactly that one. */
    val discardedWrites: Map<String, String> = emptyMap(),
    /** The bulk delete whose writes Undo takes back a page at a time, besides [transactionIds]. */
    val deleteGroup: String? = null,
    /** Undoes an action other than a transaction delete; deletes are undone by [transactionIds]. */
    val undo: (suspend () -> Unit)? = null,
    val title: UiText? = null,
    val kind: InlineMessageKind = InlineMessageKind.INFO,
    val detail: UiText? = null,
    /** Where the notice's action leads when the change can't be undone here. */
    val openRoute: AppRoute? = null,
    val actionLabel: UiText? = null,
    /** True while the change is still being applied, so the countdown starts once people can see it. */
    val applying: (() -> Boolean)? = null,
    /** A notice with this stays until the person closes it, which then runs it. */
    val onClose: (suspend () -> Unit)? = null,
    /** A rejected write the action opens. */
    val openWriteId: String? = null,
)

internal data class BudgetActionFeedback(
    val text: UiText,
    val kind: InlineMessageKind,
    val ownerRoute: AppRouteEntry,
    val actionLabel: UiText?,
)

/** One budget's row in the Sync Center. */
internal data class BudgetSyncOverview(
    val budgetId: String,
    val name: String,
    val open: Boolean,
    val locked: Boolean,
    val lastSyncedAtEpochMs: Long?,
    val failed: Boolean,
    val waiting: Int,
    val needsReview: Int,
    /** Whether the copy, and for the open budget its queue, has been read, so [waiting] is complete. */
    val counted: Boolean = true,
    /** Whether that is still being read. */
    val checking: Boolean = !counted,
)
