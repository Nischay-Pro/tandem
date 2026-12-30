package app.tandemforactual.ui.core.session.transactions

import app.tandemforactual.api.client.BudgetChangeHistory
import app.tandemforactual.data.actual.ChangeSet
import app.tandemforactual.data.actual.RowChange
import app.tandemforactual.data.actual.UndoResult
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.LocalWriteAction
import app.tandemforactual.data.store.readPendingWritesFor
import app.tandemforactual.ui.core.SENDING_STATUS
import app.tandemforactual.ui.core.TRANSACTIONS_FIELD
import app.tandemforactual.ui.core.TRANSACTION_RECORD
import app.tandemforactual.ui.core.UNCERTAIN_STATUS
import app.tandemforactual.ui.core.UNDO_SEND_POLL_MILLIS
import app.tandemforactual.ui.core.UNDO_SEND_WAIT_MILLIS
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.platform.DeviceConnectivity
import app.tandemforactual.ui.core.session.planning.noteUndone
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_api_device_offline
import app.tandemforactual.ui.generated.resources.session_undo_change_failed
import app.tandemforactual.ui.generated.resources.session_undo_open_history
import app.tandemforactual.ui.generated.resources.session_undo_partial
import app.tandemforactual.ui.generated.resources.session_undo_partial_history
import app.tandemforactual.ui.generated.resources.session_undo_still_sending
import app.tandemforactual.ui.generated.resources.sync_history_undo_done
import app.tandemforactual.ui.generated.resources.sync_history_undo_kept
import app.tandemforactual.ui.generated.resources.sync_history_undo_kept_deleted
import app.tandemforactual.ui.generated.resources.sync_history_undo_nothing
import kotlinx.coroutines.delay

/**
 * Undoes deletes that already reached Actual by reverting the change sets that deleted them, as Change history does,
 * after the ones still being sent have landed. Returns the ids still to undo, which a retry can try again.
 */
internal suspend fun TransactionController.undoSentDeletes(
    repository: LocalBudgetRepository,
    budgetId: String,
    transactionIds: Set<String>,
): Set<String> {
    if (!deletesSettled(repository, budgetId, transactionIds)) {
        showNotice(uiText(Res.string.session_undo_still_sending), budgetId, InlineMessageKind.WARNING)
        return transactionIds
    }
    if (refusedOffline(budgetId)) return transactionIds
    val password = host.scheduleActionEncryptionPasswords[budgetId]
    val history = host.insights.loadChangeHistory(budgetId, password)
    val known = undoNotices.mapTo(mutableSetOf()) { it.id }
    val outcome =
        revertDeleteSets(history, transactionIds) { id ->
            host.insights.undoChange(budgetId, id, password)?.also { host.planning.noteUndone(budgetId, id, extension = false, it) }
        }
    outcome.messageToShow(undoNotices.any { it.id !in known })?.let { (text, kind) -> showNotice(text, budgetId, kind) }
    return outcome.unresolved
}

/** Says at once that there is no network, instead of letting an undo that needs Actual time out. */
internal fun TransactionController.refusedOffline(budgetId: String): Boolean {
    if (!DeviceConnectivity.isOffline) return false
    showNotice(uiText(Res.string.session_api_device_offline), budgetId, InlineMessageKind.ERROR)
    return true
}

/** The outcome's message, or the failure when a failed undo showed nothing of its own, so a tap never ends without a word. */
internal fun DeleteUndoOutcome.messageToShow(ownNoticeShown: Boolean): Pair<UiText, InlineMessageKind>? =
    message ?: (uiText(Res.string.session_undo_change_failed) to InlineMessageKind.ERROR).takeIf { !ownNoticeShown }

/** How reverting the change sets of some deletes went: what to tell the person, if anything, and what is left to undo. */
internal class DeleteUndoOutcome(
    val message: Pair<UiText, InlineMessageKind>?,
    val unresolved: Set<String>,
)

/** Waits up to [timeoutMillis] for the deletes of [transactionIds] that are being sent; false when one still is. */
internal suspend fun deletesSettled(
    repository: LocalBudgetRepository,
    budgetId: String,
    transactionIds: Set<String>,
    timeoutMillis: Long = UNDO_SEND_WAIT_MILLIS,
): Boolean {
    suspend fun sending() =
        repository.readPendingWritesFor(budgetId, TRANSACTION_RECORD, transactionIds).any {
            it.action == LocalWriteAction.DELETE.name && it.status in IN_FLIGHT_STATUSES
        }
    var waited = 0L
    while (sending()) {
        if (waited >= timeoutMillis) return false
        delay(UNDO_SEND_POLL_MILLIS)
        waited += UNDO_SEND_POLL_MILLIS
    }
    return true
}

/**
 * Reverts each change set in [history] that deleted one of [transactionIds] through [undo]. A set may also update the
 * parent of a split part it deletes. A set that changed anything else is left alone, since undoing it would revert
 * that too, and the person is pointed to Change history. A failed [undo] has already told the person why.
 */
internal suspend fun revertDeleteSets(
    history: BudgetChangeHistory?,
    transactionIds: Set<String>,
    undo: suspend (changeId: String) -> UndoResult?,
): DeleteUndoOutcome {
    val found = history?.changes.orEmpty().filter { set -> set.rows.any { it.row in transactionIds && it.isDelete() } }
    val (sets, shared) = found.partition { set -> set.rows.all { it.isDelete() || it.isSplitParentUpdate() } }
    val results = sets.map { it to undo(it.id) }
    val failed = results.filter { it.second == null }.flatMapTo(mutableSetOf()) { (set, _) -> set.deletedAmong(transactionIds) }
    val reverted = results.mapNotNull { it.second }
    val undone = results.filter { it.second != null }.flatMapTo(mutableSetOf()) { (set, _) -> set.deletedAmong(transactionIds) }
    val leftDeleted = shared.flatMapTo(mutableSetOf()) { it.deletedAmong(transactionIds) } - undone
    return when {
        found.isEmpty() -> {
            DeleteUndoOutcome(uiText(Res.string.session_undo_change_failed) to InlineMessageKind.ERROR, transactionIds)
        }

        sets.isEmpty() -> {
            DeleteUndoOutcome(uiText(Res.string.session_undo_open_history) to InlineMessageKind.WARNING, emptySet())
        }

        reverted.isEmpty() -> {
            val message = (uiText(Res.string.session_undo_open_history) to InlineMessageKind.WARNING).takeIf { leftDeleted.isNotEmpty() }
            DeleteUndoOutcome(message, failed)
        }

        failed.isNotEmpty() -> {
            val text =
                if (leftDeleted.isEmpty()) {
                    uiText(Res.string.session_undo_partial, reverted.size, sets.size)
                } else {
                    uiText(Res.string.session_undo_partial_history, reverted.size, sets.size)
                }
            DeleteUndoOutcome(text to InlineMessageKind.WARNING, failed)
        }

        leftDeleted.isNotEmpty() -> {
            DeleteUndoOutcome(uiText(Res.string.session_undo_open_history) to InlineMessageKind.WARNING, emptySet())
        }

        reverted.any { it.kept > 0 } -> {
            val deletedSince = reverted.all { it.gone == it.kept }
            val kept = if (deletedSince) Res.string.sync_history_undo_kept_deleted else Res.string.sync_history_undo_kept
            DeleteUndoOutcome(uiText(kept) to InlineMessageKind.WARNING, emptySet())
        }

        reverted.sumOf { it.reverted } == 0 -> {
            DeleteUndoOutcome(uiText(Res.string.sync_history_undo_nothing) to InlineMessageKind.WARNING, emptySet())
        }

        else -> {
            DeleteUndoOutcome(uiText(Res.string.sync_history_undo_done) to InlineMessageKind.SUCCESS, emptySet())
        }
    }
}

private fun ChangeSet.deletedAmong(ids: Set<String>) = rows.filter { it.isDelete() && it.row in ids }.map { it.row }

private fun RowChange.isDelete() = dataset == TRANSACTIONS_FIELD && deleted

private fun RowChange.isSplitParentUpdate() = dataset == TRANSACTIONS_FIELD && fields.all { it.column in SPLIT_PARENT_COLUMNS }

private val SPLIT_PARENT_COLUMNS = setOf("error", "isParent", "is_parent")

private val IN_FLIGHT_STATUSES = setOf(SENDING_STATUS, UNCERTAIN_STATUS)
