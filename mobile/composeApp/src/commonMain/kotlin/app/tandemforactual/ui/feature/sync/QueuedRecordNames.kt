package app.tandemforactual.ui.feature.sync

import app.tandemforactual.data.database.BudgetRecordEntity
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

internal fun TandemMobileSession.categoryName(id: String): String? = categoryRecords.nameOf(id) ?: queuedCreateName(id)

internal fun TandemMobileSession.categoryGroupName(id: String): String? = categoryGroupRecords.nameOf(id) ?: queuedCreateName(id)

private fun List<BudgetRecordEntity>.nameOf(id: String): String? = firstOrNull { it.recordId == id }?.recordName()
