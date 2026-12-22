package app.tandemforactual.ui.feature.sync

import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.ui.core.session.BudgetReorderKind
import app.tandemforactual.ui.core.session.QueuedBudgetReorder
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.budget.recordCreateKinds
import app.tandemforactual.ui.core.session.decodeBudgetReorderQueue
import app.tandemforactual.ui.core.state.recordName

/** The name [id] was queued with, for a record Actual doesn't have yet. */
internal fun TandemMobileSession.queuedCreateName(id: String): String? =
    budgetQueue.budgetReorderQueue.moves
        .firstOrNull { it.itemId == id && it.kind in recordCreateKinds }
        ?.name
        ?: storedCreateName(id)

/** The name of a create that left the queue for review, such as one rejected when its budget was replaced. */
private fun TandemMobileSession.storedCreateName(id: String): String? =
    pendingWrites
        .firstOrNull { write -> write.recordId == id && recordCreateKinds.any { it.name == write.action } }
        ?.let { decodeBudgetReorderQueue(it.patchJson).moves.singleOrNull()?.name }

/** The name of a record Actual doesn't have yet, with its last rename still waiting. */
internal fun TandemMobileSession.unsyncedName(id: String): String? =
    queuedCreateName(id)?.let { added ->
        budgetQueue.budgetReorderQueue.moves
            .lastOrNull { it.itemId == id && it.kind in categoryRenameKinds }
            ?.name ?: added
    }

/** The name [mutation] calls [id] by: adding or renaming it says the name it was added with. */
internal fun TandemMobileSession.unsyncedNameIn(
    mutation: QueuedBudgetReorder?,
    id: String?,
): String? {
    if (id == null) return null
    val naming = mutation != null && (mutation.kind in recordCreateKinds || mutation.kind in categoryRenameKinds)
    return if (naming) queuedCreateName(id) else unsyncedName(id)
}

private val categoryRenameKinds = setOf(BudgetReorderKind.RENAME_CATEGORY, BudgetReorderKind.RENAME_CATEGORY_GROUP)

internal fun TandemMobileSession.categoryName(id: String): String? = categoryRecords.nameOf(id) ?: unsyncedName(id)

internal fun TandemMobileSession.categoryGroupName(id: String): String? = categoryGroupRecords.nameOf(id) ?: unsyncedName(id)

private fun List<BudgetRecordEntity>.nameOf(id: String): String? = firstOrNull { it.recordId == id }?.recordName()
