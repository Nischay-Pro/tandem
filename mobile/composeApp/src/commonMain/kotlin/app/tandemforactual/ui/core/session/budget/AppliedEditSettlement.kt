package app.tandemforactual.ui.core.session.budget

/**
 * Settles the next edit when it's for [budgetId] and the device's copy [applied] it: sending it again only returns the
 * outcome saved then. Call it holding [BudgetEditQueue.sendMutex].
 */
internal suspend fun BudgetEditQueue.settleAppliedEdit(
    budgetId: String,
    applied: suspend (String) -> Boolean,
) {
    val next = budgetReorderQueue.moves.firstOrNull()?.takeIf { it.budgetId == budgetId && !it.refreshOnly } ?: return
    if (applied(next.operationId)) sendHeadIfStillFirst(next)
}
