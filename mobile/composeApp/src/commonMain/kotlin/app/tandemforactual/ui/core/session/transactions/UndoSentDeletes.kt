package app.tandemforactual.ui.core.session.transactions

import app.tandemforactual.api.client.BudgetChangeHistory
import app.tandemforactual.data.actual.RowChange
import app.tandemforactual.data.actual.UndoResult
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.LocalWriteAction
import app.tandemforactual.data.store.readPendingWrites
import app.tandemforactual.ui.core.SENDING_STATUS
import app.tandemforactual.ui.core.TRANSACTIONS_FIELD
import app.tandemforactual.ui.core.TRANSACTION_RECORD
import app.tandemforactual.ui.core.UNCERTAIN_STATUS
import app.tandemforactual.ui.core.UNDO_SEND_POLL_MILLIS
import app.tandemforactual.ui.core.UNDO_SEND_WAIT_MILLIS
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_undo_change_failed
import app.tandemforactual.ui.generated.resources.session_undo_still_sending
import app.tandemforactual.ui.generated.resources.sync_history_undo_done
import app.tandemforactual.ui.generated.resources.sync_history_undo_nothing
import kotlinx.coroutines.delay

/**
 * Undoes deletes that already reached Actual by reverting the change sets that deleted them, as Change history does,
 * after the ones still being sent have landed. False when it didn't work, with the reason shown, so Undo can be tried again.
 */
internal suspend fun TransactionController.undoSentDeletes(
    repository: LocalBudgetRepository,
    budgetId: String,
    transactionIds: Set<String>,
): Boolean {
    if (!deletesSettled(repository, budgetId, transactionIds)) {
        showNotice(uiText(Res.string.session_undo_still_sending), budgetId, InlineMessageKind.WARNING)
        return false
    }
    val password = host.scheduleActionEncryptionPasswords[budgetId]
    val history = host.insights.loadChangeHistory(budgetId, password)
    val (message, kind) = revertDeleteSets(history, transactionIds) { host.insights.undoChange(budgetId, it, password) }
    showNotice(message, budgetId, kind)
    return kind != InlineMessageKind.ERROR
}

/** Waits up to [timeoutMillis] for the deletes of [transactionIds] that are being sent; false when one still is. */
internal suspend fun deletesSettled(
    repository: LocalBudgetRepository,
    budgetId: String,
    transactionIds: Set<String>,
    timeoutMillis: Long = UNDO_SEND_WAIT_MILLIS,
): Boolean {
    suspend fun sending() =
        repository.readPendingWrites(budgetId).any {
            it.recordType == TRANSACTION_RECORD &&
                it.recordId in transactionIds &&
                it.action == LocalWriteAction.DELETE.name &&
                it.status in IN_FLIGHT_STATUSES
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
 * Reverts each change set in [history] that deleted one of [transactionIds] through [undo], and says how it went. A set
 * that also changed something else is left alone, since undoing it would revert that too.
 */
internal suspend fun revertDeleteSets(
    history: BudgetChangeHistory?,
    transactionIds: Set<String>,
    undo: suspend (changeId: String) -> UndoResult?,
): Pair<UiText, InlineMessageKind> {
    val sets =
        history
            ?.changes
            .orEmpty()
            .filter { set -> set.rows.any { it.row in transactionIds && it.isDelete() } && set.rows.all { it.isDelete() } }
    val results = sets.mapNotNull { undo(it.id) }
    return when {
        sets.isEmpty() || results.size < sets.size -> uiText(Res.string.session_undo_change_failed) to InlineMessageKind.ERROR
        results.sumOf { it.reverted } == 0 -> uiText(Res.string.sync_history_undo_nothing) to InlineMessageKind.WARNING
        else -> uiText(Res.string.sync_history_undo_done) to InlineMessageKind.SUCCESS
    }
}

private fun RowChange.isDelete() = dataset == TRANSACTIONS_FIELD && deleted

private val IN_FLIGHT_STATUSES = setOf(SENDING_STATUS, UNCERTAIN_STATUS)
