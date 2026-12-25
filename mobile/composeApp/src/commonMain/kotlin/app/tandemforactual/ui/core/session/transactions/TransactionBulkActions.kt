package app.tandemforactual.ui.core.session.transactions

import app.tandemforactual.data.store.BulkMergeIssue
import app.tandemforactual.data.store.BulkMergePlan
import app.tandemforactual.data.store.BulkTarget
import app.tandemforactual.data.store.BulkTransactionEdit
import app.tandemforactual.data.store.parentOwned
import app.tandemforactual.data.store.planBulkEdits
import app.tandemforactual.data.store.planBulkMerge
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.formatInteger
import app.tandemforactual.ui.core.format.pluralUiText
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.postedBillWaitingMessage
import app.tandemforactual.ui.core.session.transferSideWaitingMessage
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_bulk_approved
import app.tandemforactual.ui.generated.resources.session_bulk_category_cleared
import app.tandemforactual.ui.generated.resources.session_bulk_category_set
import app.tandemforactual.ui.generated.resources.session_bulk_marked_cleared
import app.tandemforactual.ui.generated.resources.session_bulk_marked_uncleared
import app.tandemforactual.ui.generated.resources.session_bulk_merge_amounts_differ
import app.tandemforactual.ui.generated.resources.session_bulk_merge_not_two
import app.tandemforactual.ui.generated.resources.session_bulk_merge_split
import app.tandemforactual.ui.generated.resources.session_bulk_merge_sync_first
import app.tandemforactual.ui.generated.resources.session_bulk_merged
import app.tandemforactual.ui.generated.resources.session_bulk_message_left_out
import app.tandemforactual.ui.generated.resources.session_bulk_message_skipped
import app.tandemforactual.ui.generated.resources.session_bulk_message_unchanged
import app.tandemforactual.ui.generated.resources.session_bulk_moved
import app.tandemforactual.ui.generated.resources.session_bulk_payee_cleared
import app.tandemforactual.ui.generated.resources.session_bulk_payee_set
import app.tandemforactual.ui.generated.resources.session_bulk_schedule_linked
import app.tandemforactual.ui.generated.resources.session_bulk_schedule_unlinked
import app.tandemforactual.ui.generated.resources.session_bulk_tag_added
import app.tandemforactual.ui.generated.resources.session_bulk_tag_removed
import app.tandemforactual.ui.generated.resources.session_bulk_transaction_count
import app.tandemforactual.ui.generated.resources.session_dot_pair

/** Applies [edit] to every selected transaction as one action with one undo, through the outbox like any edit. */
internal suspend fun TransactionController.applyBulkEdit(
    budgetId: String,
    ids: List<String>,
    edit: BulkTransactionEdit,
): Boolean = applyBulkEdits(budgetId, ids, listOf(edit), bulkEditVerb(edit))

/**
 * Applies several [edits], such as a rule's actions, to every selected transaction as one action: each transaction
 * gets one write with every field, so one undo takes it all back. A few hundred rows are read, planned and queued at
 * a time, so the memory used does not depend on how many are selected.
 */
internal suspend fun TransactionController.applyBulkEdits(
    budgetId: String,
    ids: List<String>,
    edits: List<BulkTransactionEdit>,
    verb: UiText,
): Boolean {
    if (!canWriteBulk()) return false
    val context = bulkEditContext()
    val linesShareTheirSplit = edits.all { it.parentOwned() }
    return runBulkBatches(budgetId, ids, verb) { selection, run ->
        val targets = selection.targets.unplannedLines(run, linesShareTheirSplit)
        val plan = planBulkEdits(targets, edits, context)
        val now = host.nowEpochMillis()
        val writes = plan.changes.mapNotNull { (target, fields) -> selection.updateWrite(budgetId, target.id, fields, now) }
        BulkBatch(writes, plan.skipped + plan.changes.size - writes.size)
    }
}

/** The targets whose split hasn't been planned in an earlier batch; a split's lines met in a later batch follow the first. */
private fun List<BulkTarget>.unplannedLines(
    run: BulkRun,
    share: Boolean,
): List<BulkTarget> {
    if (!share) return this
    val fresh = filter { it.parent?.id !in run.owners }
    run.owners += fresh.mapNotNull { it.parent?.id }
    return fresh
}

private fun TransactionController.refuseWaiting(selection: BulkSelection): Boolean {
    host.reportTransactionWriteMessage(
        if (selection.postedBills.all { it in selection.transferSides }) transferSideWaitingMessage(null) else postedBillWaitingMessage(),
    )
    return false
}

/** Merges two transactions as Actual does: one keeps the other's details and the other is deleted, as one action. */
internal suspend fun TransactionController.mergeTransactions(
    budgetId: String,
    ids: List<String>,
): Boolean {
    if (!canWriteBulk()) return false
    val selection = readBulkSelection(budgetId, ids) ?: return false
    if (selection.postedBills.isNotEmpty()) return refuseWaiting(selection)
    val planned = planBulkMerge(selection.targets)
    val plan = planned.first
    if (plan == null) {
        host.reportTransactionWriteMessage(bulkMergeIssueMessage(planned.second))
        return false
    }
    val writes = mergeWrites(selection, budgetId, plan)
    if (writes == null) {
        host.reportTransactionWriteMessage(uiText(Res.string.session_bulk_merge_sync_first))
        return false
    }
    return enqueueBulk(budgetId, writes, uiText(Res.string.session_bulk_merged), selection.group)
}

private fun TransactionController.mergeWrites(
    selection: BulkSelection,
    budgetId: String,
    plan: BulkMergePlan,
): List<BulkWrite>? {
    val now = host.nowEpochMillis()
    val waiting = listOf(plan.keep, plan.drop).any { selection.pending[it.id].orEmpty().isNotEmpty() }
    val keep = if (plan.keepFields.isEmpty()) null else selection.updateWrite(budgetId, plan.keep.id, plan.keepFields, now)
    val drop = selection.deleteWrite(budgetId, plan.drop.id, now)
    val keepRefused = keep == null && plan.keepFields.isNotEmpty()
    return listOfNotNull(keep, drop).takeUnless { waiting || drop == null || keepRefused }
}

/** Why two transactions can't merge, or null when they can. */
internal fun bulkMergeIssueMessage(issue: BulkMergeIssue?): UiText? =
    when (issue) {
        BulkMergeIssue.NOT_TWO -> uiText(Res.string.session_bulk_merge_not_two)
        BulkMergeIssue.AMOUNTS_DIFFER -> uiText(Res.string.session_bulk_merge_amounts_differ)
        BulkMergeIssue.SPLIT -> uiText(Res.string.session_bulk_merge_split)
        null -> null
    }

internal fun bulkEditVerb(edit: BulkTransactionEdit): UiText =
    when (edit) {
        is BulkTransactionEdit.SetCategory -> {
            uiText(if (edit.categoryId == null) Res.string.session_bulk_category_cleared else Res.string.session_bulk_category_set)
        }

        is BulkTransactionEdit.AddTag -> {
            uiText(Res.string.session_bulk_tag_added)
        }

        is BulkTransactionEdit.RemoveTag -> {
            uiText(Res.string.session_bulk_tag_removed)
        }

        is BulkTransactionEdit.SetCleared -> {
            uiText(if (edit.cleared) Res.string.session_bulk_marked_cleared else Res.string.session_bulk_marked_uncleared)
        }

        is BulkTransactionEdit.MoveToAccount -> {
            uiText(Res.string.session_bulk_moved)
        }

        is BulkTransactionEdit.SetPayee -> {
            uiText(if (edit.payeeId == null) Res.string.session_bulk_payee_cleared else Res.string.session_bulk_payee_set)
        }

        is BulkTransactionEdit.LinkSchedule -> {
            uiText(if (edit.scheduleId == null) Res.string.session_bulk_schedule_unlinked else Res.string.session_bulk_schedule_linked)
        }

        BulkTransactionEdit.MarkReviewed -> {
            uiText(Res.string.session_bulk_approved)
        }
    }

/** "Category set · 3 transactions, 1 unchanged". */
internal fun bulkMessage(
    verb: UiText,
    changed: Int,
    unchanged: Int,
    leftOut: Int = 0,
    skipped: Int = 0,
): UiText {
    val count = pluralUiText(Res.plurals.session_bulk_transaction_count, changed, formatInteger(changed))
    val message =
        if (unchanged > 0) {
            uiText(Res.string.session_bulk_message_unchanged, verb, count, formatInteger(unchanged))
        } else {
            uiText(Res.string.session_dot_pair, verb, count)
        }
    val withLeftOut =
        if (leftOut > 0) {
            val left = pluralUiText(Res.plurals.session_bulk_transaction_count, leftOut, formatInteger(leftOut))
            uiText(Res.string.session_bulk_message_left_out, message, left)
        } else {
            message
        }
    return if (skipped > 0) {
        uiText(
            Res.string.session_bulk_message_skipped,
            withLeftOut,
            pluralUiText(Res.plurals.session_bulk_transaction_count, skipped, formatInteger(skipped)),
        )
    } else {
        withLeftOut
    }
}
