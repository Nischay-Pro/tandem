package app.tandemforactual.ui.core.session.transactions

import app.tandemforactual.ui.core.BULK_BATCH_SIZE
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.formatInteger
import app.tandemforactual.ui.core.format.pluralUiText
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.postedBillWaitingMessage
import app.tandemforactual.ui.core.session.storageSwappedSinceAsked
import app.tandemforactual.ui.core.session.transferSideWaitingMessage
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_bulk_nothing_to_change
import app.tandemforactual.ui.generated.resources.session_bulk_rest_unchanged
import app.tandemforactual.ui.generated.resources.session_bulk_skipped_all
import app.tandemforactual.ui.generated.resources.session_bulk_transaction_count
import kotlin.uuid.Uuid

internal class BulkBatch(
    val writes: List<BulkWrite>,
    val unchanged: Int,
)

/** Reads, plans and queues [ids] a batch at a time inside one undo group, then offers the one undo. */
internal suspend fun TransactionController.runBulkBatches(
    budgetId: String,
    ids: List<String>,
    verb: UiText,
    plan: suspend (BulkSelection, BulkRun) -> BulkBatch,
): Boolean {
    val run = BulkRun(Uuid.random().toString())
    val progress = BulkProgress(this, budgetId, verb, ids.size)
    val failed = bulkBatchLoop(budgetId, ids, run, progress, plan)
    progress.finish()
    if (run.changed > 0) {
        val said = progress.stopped(bulkMessage(verb, run.changed, run.unchanged, run.leftOut, run.skipped), run.processed)
        offerBulkUndo(budgetId, run, if (failed) uiText(Res.string.session_bulk_rest_unchanged, said) else said)
    } else if (!failed) {
        if (run.lastWaiting != null) return refuseWaiting(run)
        host.reportTransactionWriteMessage(
            if (run.skipped > 0) {
                val count = pluralUiText(Res.plurals.session_bulk_transaction_count, run.skipped, formatInteger(run.skipped))
                uiText(Res.string.session_bulk_skipped_all, count)
            } else {
                uiText(Res.string.session_bulk_nothing_to_change)
            },
        )
    } else {
        host.loadLocalRecords(budgetId)
    }
    return !failed && !progress.cancelled && run.changed > 0
}

/** Runs the batches in order; true when one failed or read-only mode stopped the run, false when it finished or was cancelled. */
private suspend fun TransactionController.bulkBatchLoop(
    budgetId: String,
    ids: List<String>,
    run: BulkRun,
    progress: BulkProgress,
    plan: suspend (BulkSelection, BulkRun) -> BulkBatch,
): Boolean {
    var failed = false
    for ((index, chunk) in ids.chunked(BULK_BATCH_SIZE).withIndex()) {
        val readOnly = !progress.cancelled && index > 0 && host.refuseWriteInReadOnlyMode()
        val stopped = readOnly || host.storageSwappedSinceAsked()
        failed = stopped || (!progress.cancelled && !bulkBatchStep(budgetId, chunk, run, progress, plan))
        if (failed || progress.cancelled) break
    }
    return failed
}

private suspend fun TransactionController.bulkBatchStep(
    budgetId: String,
    chunk: List<String>,
    run: BulkRun,
    progress: BulkProgress,
    plan: suspend (BulkSelection, BulkRun) -> BulkBatch,
): Boolean {
    progress.step(run.processed)
    val selection = readBulkSelection(budgetId, chunk, run.group)
    val done = selection != null && queueSelected(budgetId, selection, run, plan)
    if (done) {
        run.processed += chunk.size
        betweenBulkBatches()
    }
    return done
}

private suspend fun TransactionController.queueSelected(
    budgetId: String,
    selection: BulkSelection,
    run: BulkRun,
    plan: suspend (BulkSelection, BulkRun) -> BulkBatch,
): Boolean {
    if (selection.postedBills.isNotEmpty()) run.lastWaiting = selection
    run.leftOut += selection.postedBills.size
    run.waitingTransfersOnly = run.waitingTransfersOnly && selection.postedBills.all { it in selection.transferSides }
    val batch = plan(selection, run)
    run.unchanged += batch.unchanged
    val skippedBefore = run.skipped
    val queued = batch.writes.isEmpty() || queueBulkBatch(budgetId, batch.writes, run)
    if (queued) run.changed += batch.writes.size - (run.skipped - skippedBefore)
    return queued
}

private fun TransactionController.refuseWaiting(run: BulkRun): Boolean {
    host.reportTransactionWriteMessage(if (run.waitingTransfersOnly) transferSideWaitingMessage(null) else postedBillWaitingMessage())
    return false
}
