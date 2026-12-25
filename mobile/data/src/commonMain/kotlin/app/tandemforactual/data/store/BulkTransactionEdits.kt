package app.tandemforactual.data.store

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** One change made to every selected transaction, as Actual's batch edit offers it. */
sealed interface BulkTransactionEdit {
    data class SetCategory(
        val categoryId: String?,
    ) : BulkTransactionEdit

    data class AddTag(
        val tag: String,
    ) : BulkTransactionEdit

    data class RemoveTag(
        val tag: String,
    ) : BulkTransactionEdit

    data class SetCleared(
        val cleared: Boolean,
    ) : BulkTransactionEdit

    data class MoveToAccount(
        val accountId: String,
    ) : BulkTransactionEdit

    data class SetPayee(
        val payeeId: String?,
    ) : BulkTransactionEdit

    data class LinkSchedule(
        val scheduleId: String?,
    ) : BulkTransactionEdit

    /** Approves transactions waiting under To approve by taking Actual's `#unreviewed` tag out of their notes. */
    data object MarkReviewed : BulkTransactionEdit
}

/** A selected transaction: its local record id and the body the device shows for it. */
data class BulkTarget(
    val id: String,
    val body: JsonObject,
    /** The split it is a line of, for the fields a line takes from its parent. */
    val parent: BulkTarget? = null,
)

/** What the budget says about accounts and payees, for the rules Actual applies to transfers and off-budget accounts. */
data class BulkEditContext(
    val offBudgetAccounts: Set<String> = emptySet(),
    val transferAccountByPayee: Map<String, String> = emptyMap(),
)

/** The fields to write on each transaction, and how many selected ones the edit leaves alone. */
data class BulkEditPlan(
    val changes: List<Pair<BulkTarget, JsonObject>>,
    val skipped: Int,
)

/**
 * Plans [edit] the way Actual's batch edit applies it: a split line's account and cleared flag belong to its split,
 * a reconciled transaction keeps its cleared flag, moving to another account unreconciles, and a transfer between
 * two budget accounts has no category to set.
 */
fun planBulkEdit(
    selected: List<BulkTarget>,
    edit: BulkTransactionEdit,
    context: BulkEditContext = BulkEditContext(),
): BulkEditPlan {
    val changes = LinkedHashMap<String, Pair<BulkTarget, JsonObject>>()
    for (target in selected) {
        val owner = if (edit.parentOwned()) target.parent ?: target else target
        if (owner.id in changes) continue
        val fields = bulkFields(owner.body, edit, context).filter { (field, value) -> owner.body[field].orJsonNull() != value }
        if (fields.isNotEmpty()) changes[owner.id] = owner to JsonObject(fields)
    }
    val owners = selected.map { if (edit.parentOwned()) (it.parent ?: it).id else it.id }.toSet()
    return BulkEditPlan(changes.values.toList(), owners.size - changes.size)
}

/**
 * Plans several [edits] as one change, such as a rule's actions: each edit sees the fields the earlier ones set, and
 * each transaction gets one set of fields carrying all of them.
 */
fun planBulkEdits(
    selected: List<BulkTarget>,
    edits: List<BulkTransactionEdit>,
    context: BulkEditContext = BulkEditContext(),
): BulkEditPlan {
    var targets = selected
    val merged = LinkedHashMap<String, Pair<BulkTarget, JsonObject>>()
    val owners = mutableSetOf<String>()
    for (edit in edits) {
        val plan = planBulkEdit(targets, edit, context)
        owners += targets.map { if (edit.parentOwned()) (it.parent ?: it).id else it.id }
        plan.changes.forEach { (target, fields) ->
            val before = merged[target.id]
            merged[target.id] = (before?.first ?: target) to JsonObject(before?.second.orEmpty() + fields)
        }
        val changed = plan.changes.associate { (target, fields) -> target.id to fields }
        targets = targets.map { it.withFields(changed) }
    }
    return BulkEditPlan(merged.values.toList(), owners.size - merged.size)
}

private fun BulkTarget.withFields(changed: Map<String, JsonObject>): BulkTarget =
    copy(body = changed[id]?.let { JsonObject(body + it) } ?: body, parent = parent?.withFields(changed))

/** Whether the edit changes a split line's own split, so selecting several lines of one split edits it once. */
fun BulkTransactionEdit.parentOwned() = this is BulkTransactionEdit.SetCleared || this is BulkTransactionEdit.MoveToAccount

private fun bulkFields(
    body: JsonObject,
    edit: BulkTransactionEdit,
    context: BulkEditContext,
): Map<String, JsonElement> =
    when (edit) {
        is BulkTransactionEdit.SetCategory -> {
            if (body.isBulkSplit() || !body.takesCategory(context)) emptyMap() else mapOf("category" to edit.categoryId.jsonOrNull())
        }

        is BulkTransactionEdit.AddTag -> {
            mapOf("notes" to addNoteTag(body.bulkText("notes"), edit.tag).jsonOrNull())
        }

        is BulkTransactionEdit.RemoveTag -> {
            mapOf("notes" to removeNoteTag(body.bulkText("notes"), edit.tag).jsonOrNull())
        }

        is BulkTransactionEdit.SetCleared -> {
            if (body.bulkFlag("reconciled")) emptyMap() else mapOf("cleared" to JsonPrimitive(edit.cleared))
        }

        is BulkTransactionEdit.MoveToAccount -> {
            moveFields(body, edit.accountId, context)
        }

        is BulkTransactionEdit.SetPayee -> {
            mapOf("payee" to edit.payeeId.jsonOrNull())
        }

        is BulkTransactionEdit.LinkSchedule -> {
            mapOf("schedule" to edit.scheduleId.jsonOrNull())
        }

        BulkTransactionEdit.MarkReviewed -> {
            body
                .bulkText("notes")
                .takeIf(::isUnreviewed)
                ?.let { mapOf("notes" to JsonPrimitive(markReviewed(it))) }
                .orEmpty()
        }
    }

private fun moveFields(
    body: JsonObject,
    accountId: String,
    context: BulkEditContext,
): Map<String, JsonElement> {
    val transferTo = body.bulkText("payee")?.let(context.transferAccountByPayee::get)
    if (body.bulkText("account") == accountId || transferTo == accountId) return emptyMap()
    val fields = linkedMapOf<String, JsonElement>("account" to JsonPrimitive(accountId), "reconciled" to JsonPrimitive(false))
    if (accountId in context.offBudgetAccounts && !body.isBulkSplit()) fields["category"] = JsonNull
    return fields
}

/**
 * Whether a transaction has a category, as Actual decides: never in an off-budget account, nor for a transfer to another
 * budget account. A transfer to an off-budget account has one, since the money leaves the budget. [transferToOffBudget]
 * is null when it isn't a transfer.
 */
fun transactionTakesCategory(
    inOffBudgetAccount: Boolean,
    transferToOffBudget: Boolean?,
): Boolean = !inOffBudgetAccount && transferToOffBudget != false

private fun JsonObject.takesCategory(context: BulkEditContext): Boolean =
    transactionTakesCategory(
        inOffBudgetAccount = bulkText("account") in context.offBudgetAccounts,
        transferToOffBudget = bulkText("payee")?.let(context.transferAccountByPayee::get)?.let { it in context.offBudgetAccounts },
    )

/** Actual's cleared toggle: clear them all when any is uncleared, otherwise unclear them. */
fun bulkClearedValue(selected: List<BulkTarget>): Boolean = selected.any { !(it.parent ?: it).body.bulkFlag("cleared") }

/** How many of the transactions the edit would touch are reconciled, which Actual asks about first. */
fun bulkReconciledCount(selected: List<BulkTarget>): Int =
    selected.map { it.parent ?: it }.distinctBy { it.id }.count { it.body.bulkFlag("reconciled") }
