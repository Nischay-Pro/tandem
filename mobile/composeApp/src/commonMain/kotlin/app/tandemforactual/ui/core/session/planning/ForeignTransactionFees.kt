package app.tandemforactual.ui.core.session.planning

import app.tandemforactual.data.planning.ForeignTransactionFee
import app.tandemforactual.data.planning.saveForeignTransactionFee
import app.tandemforactual.data.planning.useRecentCurrency
import app.tandemforactual.data.store.reasonFor

/** Saves what a card charges for foreign purchases and how the fee is recorded; read-only mode says why and saves nothing. */
internal suspend fun PlanningController.saveForeignTransactionFee(
    budgetId: String,
    fee: ForeignTransactionFee,
): Boolean = writableStore(budgetId)?.saveForeignTransactionFee(fee) != null

/** Puts [code] first among the recent currencies; skipped quietly while the budget is read-only. */
internal suspend fun PlanningController.useRecentCurrency(
    budgetId: String,
    code: String,
) {
    if (writeLock.reasonFor(budgetId) != null) return
    planningStore(budgetId)?.useRecentCurrency(code)
}
