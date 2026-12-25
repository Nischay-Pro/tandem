package app.tandemforactual.ui.core.session.transactions

import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.LocalOperationConflictException
import app.tandemforactual.data.store.LocalRecordProjection
import app.tandemforactual.data.store.LocalWriteAction
import app.tandemforactual.data.store.LocalWriteRequest
import app.tandemforactual.data.store.bulkGroupOf
import app.tandemforactual.data.store.bulkGroupWrites
import app.tandemforactual.data.store.discardWrite
import app.tandemforactual.data.store.enqueueWrite
import app.tandemforactual.data.store.enqueueWrites
import app.tandemforactual.data.store.findWrite
import app.tandemforactual.ui.core.BULK_BATCH_SIZE
import app.tandemforactual.ui.core.BULK_PROGRESS_FROM_ROWS
import app.tandemforactual.ui.core.QUEUED_STATUS
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.formatInteger
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.UndoNotice
import app.tandemforactual.ui.core.session.conflictMessage
import app.tandemforactual.ui.core.session.localStorageFailureMessage
import app.tandemforactual.ui.core.session.recoverExpected
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_bulk_cancel
import app.tandemforactual.ui.generated.resources.session_bulk_change_failed
import app.tandemforactual.ui.generated.resources.session_bulk_nothing_to_change
import app.tandemforactual.ui.generated.resources.session_bulk_progress
import app.tandemforactual.ui.generated.resources.session_bulk_stopped
import app.tandemforactual.ui.generated.resources.session_bulk_undo_partial
import app.tandemforactual.ui.generated.resources.session_bulk_undo_partial_title
import kotlin.uuid.Uuid

internal class BulkUndoStep(
    val operationId: String,
    val previous: OutboxOperationEntity,
)

/**
 * What a bulk action has done so far, kept small however many rows it covers: counts, the ids of splits and transfers
 * already planned, and the waiting writes it replaced. Everything else it queued is found again by its [group].
 */
internal class BulkRun(
    val group: String,
) {
    val replaced = ArrayList<BulkUndoStep>()
    val owners = HashSet<String>()
    var changed = 0
    var unchanged = 0
    var leftOut = 0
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
            run {
                val queued = repository.enqueueWrites(writes.map(BulkWrite::request))
                queued.zip(writes).forEach { (write, bulk) ->
                    val previous = bulk.previous
                    if (write.replacedUnsent && previous != null && bulkGroupOf(previous.idempotencyKey) != tally.group) {
                        tally.replaced += BulkUndoStep(write.operation.operationId, previous)
                    }
                }
                true
            }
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
            { cancel() },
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
 * Takes back every write of a bulk action that is still on this device, a portion at a time; the rest are undone from
 * Change History.
 */
private suspend fun TransactionController.undoBulk(
    budgetId: String,
    tally: BulkRun,
) {
    val repository = host.repository ?: return
    val synced = repository.undoReplaced(tally) + repository.undoGroup(tally.group)
    host.loadLocalRecords(budgetId)
    if (synced > 0) {
        showSaveNotice(
            budgetId,
            uiText(Res.string.session_bulk_undo_partial_title),
            uiText(Res.string.session_bulk_undo_partial),
            InlineMessageKind.WARNING,
            null,
        )
    }
}

/** Puts back the waiting writes the action replaced; how many could not be, because they were sent meanwhile. */
private suspend fun LocalBudgetRepository.undoReplaced(tally: BulkRun): Int =
    tally.replaced.count { step ->
        val write = findWrite(step.operationId)
        val undone =
            write != null &&
                write.isStillLocal() &&
                recoverExpected({ enqueueWrite(step.previous.restored()).let { true } }, { false })
        !undone
    }

/** Discards the group's writes still on this device, a page at a time; how many could not be. */
private suspend fun LocalBudgetRepository.undoGroup(group: String): Int {
    var synced = 0
    var after = ""
    while (true) {
        val page = bulkGroupWrites(group, after, BULK_BATCH_SIZE)
        if (page.isEmpty()) return synced
        synced +=
            page.count { write -> !(write.isStillLocal() && recoverExpected({ discardWrite(write.operationId).let { true } }, { false })) }
        after = page.last().operationId
    }
}

private fun OutboxOperationEntity.isStillLocal() = status == QUEUED_STATUS && serverOperationId == null

private fun OutboxOperationEntity.restored(): LocalWriteRequest {
    val operationId = Uuid.random().toString()
    return LocalWriteRequest(
        operationId = operationId,
        idempotencyKey = operationId,
        budgetId = budgetId,
        recordType = recordType,
        recordId = recordId,
        action = LocalWriteAction.valueOf(action),
        baseRevision = baseRevision,
        baseSnapshotJson = baseSnapshotJson,
        patchJson = patchJson,
        optimisticJson = optimisticJson,
        createdAtEpochMs = createdAtEpochMs,
        optimisticProjection =
            LocalRecordProjection(
                optimisticRecordDate,
                optimisticAccountId,
                optimisticCategoryId,
                optimisticPayeeId,
                optimisticAmountMinor,
                optimisticBudgetMonth,
            ),
    )
}
