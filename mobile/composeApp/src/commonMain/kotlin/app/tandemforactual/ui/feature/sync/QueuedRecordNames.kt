package app.tandemforactual.ui.feature.sync

import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.budget.recordCreateKinds
import app.tandemforactual.ui.core.state.recordName

/** The name [id] was queued with, for a record Actual doesn't have yet. */
internal fun TandemMobileSession.queuedCreateName(id: String): String? =
    budgetQueue.budgetReorderQueue.moves
        .firstOrNull { it.itemId == id && it.kind in recordCreateKinds }
        ?.name

internal fun TandemMobileSession.categoryName(id: String): String? = categoryRecords.nameOf(id) ?: queuedCreateName(id)

internal fun TandemMobileSession.categoryGroupName(id: String): String? = categoryGroupRecords.nameOf(id) ?: queuedCreateName(id)

private fun List<BudgetRecordEntity>.nameOf(id: String): String? = firstOrNull { it.recordId == id }?.recordName()
