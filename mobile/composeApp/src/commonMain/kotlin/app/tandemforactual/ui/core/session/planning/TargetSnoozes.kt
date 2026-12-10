package app.tandemforactual.ui.core.session.planning

import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.budget_target_snoozed_notice
import app.tandemforactual.ui.generated.resources.budget_target_unsnoozed_notice

/** Snoozes the category's target for [month], with the planning undo notice. */
internal suspend fun TandemMobileSession.snoozeTarget(
    budgetId: String,
    categoryId: String,
    categoryName: String,
    month: String,
): Boolean =
    savePlanningWithUndo(budgetId, uiText(Res.string.budget_target_snoozed_notice, categoryName)) {
        planning.snoozeTarget(budgetId, categoryId, month)
    }

/** Lets the category's target count again, with the planning undo notice. */
internal suspend fun TandemMobileSession.unsnoozeTarget(
    budgetId: String,
    categoryId: String,
    categoryName: String,
): Boolean =
    savePlanningWithUndo(budgetId, uiText(Res.string.budget_target_unsnoozed_notice, categoryName)) {
        planning.unsnoozeTarget(budgetId, categoryId)
    }
