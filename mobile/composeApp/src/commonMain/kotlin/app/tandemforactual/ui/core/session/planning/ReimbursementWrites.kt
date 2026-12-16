package app.tandemforactual.ui.core.session.planning

import app.tandemforactual.data.planning.Reimbursement
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.session.TandemMobileSession

/** Starts tracking [item] or saves a change to it, with an undo notice. False when nothing was saved. */
internal suspend fun TandemMobileSession.saveReimbursementWithUndo(
    budgetId: String,
    item: Reimbursement,
    message: UiText,
): Boolean = savePlanningWithUndo(budgetId, message) { planning.saveReimbursement(budgetId, item) }

/** Stops tracking the reimbursement for [transactionId], with an undo notice that brings it back. */
internal suspend fun TandemMobileSession.removeReimbursementWithUndo(
    budgetId: String,
    transactionId: String,
    message: UiText,
): Boolean = savePlanningWithUndo(budgetId, message) { planning.deleteReimbursement(budgetId, transactionId) }
