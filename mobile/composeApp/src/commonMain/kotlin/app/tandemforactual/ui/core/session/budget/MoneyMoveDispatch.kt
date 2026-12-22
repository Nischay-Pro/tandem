package app.tandemforactual.ui.core.session.budget

import app.tandemforactual.api.client.moveMoneyBetweenCategories
import app.tandemforactual.api.client.undoMoneyMove
import app.tandemforactual.ui.core.AMOUNT_MINOR_FIELD
import app.tandemforactual.ui.core.FROM_CATEGORY_ID_FIELD
import app.tandemforactual.ui.core.MONTH_FIELD
import app.tandemforactual.ui.core.NOTE_AMOUNT_FIELD
import app.tandemforactual.ui.core.TO_CATEGORY_ID_FIELD
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.QueuedBudgetReorder
import app.tandemforactual.ui.core.session.optionalString
import app.tandemforactual.ui.core.session.requirePayload
import app.tandemforactual.ui.core.session.requiredLong
import app.tandemforactual.ui.core.session.requiredString
import app.tandemforactual.ui.core.session.undoneMove
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_money_move_failed

/** A move between two categories, or the undo of one, which puts back both categories' earlier assigned amounts. */
internal suspend fun BudgetEditQueue.sendMoneyMoveBetween(request: QueuedBudgetReorder): Boolean {
    val payload = request.requirePayload()
    val month = payload.requiredString(MONTH_FIELD)
    val undone = payload.undoneMove()
    return host.feedback.performBudgetAction(
        request.budgetId,
        request.encryptionPassword,
        uiText(Res.string.session_money_move_failed),
        null,
    ) {
        if (undone != null) {
            host.apiClient.undoMoneyMove(request.budgetId, month, undone, request.encryptionPassword, request.operationId)
        } else {
            host.apiClient.moveMoneyBetweenCategories(
                request.budgetId,
                month,
                payload.requiredString(FROM_CATEGORY_ID_FIELD),
                payload.requiredString(TO_CATEGORY_ID_FIELD),
                payload.requiredLong(AMOUNT_MINOR_FIELD),
                request.encryptionPassword,
                request.operationId,
                payload.optionalString(NOTE_AMOUNT_FIELD),
            )
        }
    }
}
