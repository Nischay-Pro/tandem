package app.tandemforactual.ui.core.session.transactions

import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.LocalOperationConflictException
import app.tandemforactual.data.store.discardBulkGroup
import app.tandemforactual.data.store.enqueueWrite
import app.tandemforactual.data.store.enqueueWrites
import app.tandemforactual.ui.core.BULK_BATCH_SIZE
import app.tandemforactual.ui.core.BULK_PROGRESS_FROM_ROWS
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.formatInteger
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.UndoNotice
import app.tandemforactual.ui.core.session.conflictMessage
import app.tandemforactual.ui.core.session.localStorageFailureMessage
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_bulk_cancel
import app.tandemforactual.ui.generated.resources.session_bulk_change_failed
import app.tandemforactual.ui.generated.resources.session_bulk_nothing_to_change
import app.tandemforactual.ui.generated.resources.session_bulk_progress
import app.tandemforactual.ui.generated.resources.session_bulk_stopped

/**
 * What a bulk action has done so far, kept small however many rows it covers: counts and the ids of splits and transfers
 * already planned. Everything it queued or replaced is found again by its [group].
 */
internal class BulkRun(
    val group: String,
) {
    val owners = HashSet<String>()
    var changed = 0
    var unchanged = 0
    var leftOut = 0
    var skipped = 0
    var waitingTransfersOnly = true
    var processed = 0
    var lastWaiting: BulkSelection? = null
}

/** Queues one batch of a bulk action, in one transaction, and notes what it replaced. False when it could not be queued. */
internal suspend fun TransactionController.queueBulkBatch(
    budgetId: String,
    writes: List<BulkWrite>,
    tally: BulkRun,
): Boolean {
    val repository = host.repository ?: return false
    return savingTransaction(
        {
            queueAll(repository, writes, tally)
            true
        },
        { error ->
            if (error is LocalOperationConflictException) {
                host.reportTransactionWriteMessage(conflictMessage(error))
            } else {
                host.reportTransactionWriteMessage(localStorageFailureMessage(error, uiText(Res.string.session_bulk_change_failed)))
            }
            false
        },
    )
}

/** Queues [writes] together; if one is stale, queues them one by one and skips the stale ones, counting them in [tally]. */
internal suspend fun queueAll(
    repository: LocalBudgetRepository,
    writes: List<BulkWrite>,
    tally: BulkRun,
) {
    val together =
        try {
            repository.enqueueWrites(writes.map(BulkWrite::request))
        } catch (_: LocalOperationConflictException) {
            null
        }
    if (together != null) return
    writes.forEach { bulk ->
        try {
            repository.enqueueWrite(bulk.request)
        } catch (_: LocalOperationConflictException) {
            tally.skipped++
        }
    }
}

/** A notice that says how far a long bulk action has got, with a Cancel; returns its id. */
private fun TransactionController.showBulkProgress(
    message: UiText,
    budgetId: String,
    cancel: () -> Unit,
): Long {
    var shown = 0L
    pushUndoNotice {
        shown = it
        UndoNotice(
            it,
            message,
            budgetId,
            emptySet(),
            undo = { cancel() },
            actionLabel = uiText(Res.string.session_bulk_cancel),
            applying = { true },
        )
    }
    return shown
}

/** The progress notice of a long bulk action, with a Cancel that stops it after the batch in hand. */
internal class BulkProgress(
    private val controller: TransactionController,
    private val budgetId: String,
    private val verb: UiText,
    private val total: Int,
) {
    var cancelled = false
        private set
    private var noticeId: Long? = null

    fun step(done: Int) {
        if (total <= BULK_PROGRESS_FROM_ROWS) return
        val message = uiText(Res.string.session_bulk_progress, verb, formatInteger(done), formatInteger(total))
        noticeId?.let(controller::dismissUndoNotice)
        noticeId = controller.showBulkProgress(message, budgetId) { cancelled = true }
    }

    fun finish() {
        noticeId?.let(controller::dismissUndoNotice)
    }

    /** [message], saying where the action stopped when it was cancelled. */
    fun stopped(
        message: UiText,
        done: Int,
    ): UiText = if (cancelled) uiText(Res.string.session_bulk_stopped, message, formatInteger(done), formatInteger(total)) else message
}

/** Shows the one undo notice for everything [tally] queued. */
internal suspend fun TransactionController.offerBulkUndo(
    budgetId: String,
    tally: BulkRun,
    message: UiText,
) {
    host.loadLocalRecords(budgetId)
    showUndoNotice(message, budgetId) { undoBulk(budgetId, tally) }
}

/** Queues every write of a bulk action and offers one undo for all of them. */
internal suspend fun TransactionController.enqueueBulk(
    budgetId: String,
    writes: List<BulkWrite>,
    message: UiText,
    group: String,
): Boolean {
    if (host.repository == null) return false
    if (writes.isEmpty()) {
        host.reportTransactionWriteMessage(uiText(Res.string.session_bulk_nothing_to_change))
        return false
    }
    val tally = BulkRun(group)
    val queued = queueBulkBatch(budgetId, writes, tally)
    if (queued) offerBulkUndo(budgetId, tally, message) else host.loadLocalRecords(budgetId)
    return queued
}

/**
 * Takes back every write of a bulk action that is still on this device, a portion at a time, and puts back the edits it
 * replaced; the rest are undone from Change History.
 */
private suspend fun TransactionController.undoBulk(
    budgetId: String,
    tally: BulkRun,
) {
    val repository = host.repository ?: return
    if (host.refuseWriteInReadOnlyMode()) return
    val result = repository.discardBulkGroup(budgetId, tally.group, BULK_BATCH_SIZE)
    host.loadLocalRecords(budgetId)
    showBulkUndoResult(budgetId, result)
}
