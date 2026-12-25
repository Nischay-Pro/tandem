package app.tandemforactual.ui.feature.budget.components

import app.tandemforactual.data.actual.GoalTemplateOutcome
import app.tandemforactual.data.actual.noteWithoutTemplateLine
import app.tandemforactual.ui.core.format.named
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.EditIdentity
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.budget.applyGoalTemplates
import app.tandemforactual.ui.core.session.budget.previewGoalTemplates
import app.tandemforactual.ui.core.session.budget.setBudgetCategoryNote
import app.tandemforactual.ui.core.session.budget.undoEdit
import app.tandemforactual.ui.core.state.LiveCategorySummary
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.budget_template_removed_notice
import app.tandemforactual.ui.generated.resources.budget_templates_applied_notice
import app.tandemforactual.ui.generated.resources.budget_templates_applied_unchanged
import app.tandemforactual.ui.generated.resources.budget_undo_set_hidden

/** Works out the category's templates from the device's copy and applies them, unless a template has a problem. */
internal suspend fun TandemMobileSession.applyCategoryTemplates(
    target: BudgetMonthTarget,
    category: LiveCategorySummary,
    skipped: Set<String>,
    money: ((Long) -> String)?,
): Boolean {
    val ids = listOf(category.id)
    val preview = budgetEdits.previewGoalTemplates(target.budgetId, target.month, true, ids, skipped, target.encryptionPassword)
    return preview != null && preview.errors.isEmpty() && applyCategoryTemplatesWithUndo(target, category, skipped, preview, money)
}

/**
 * Applies the category's templates as [preview] worked them out. Like Actual's apply for chosen categories, this replaces
 * what's assigned, so Undo puts the amount back and the notice says what changed; [money] is null while amounts are hidden.
 */
internal suspend fun TandemMobileSession.applyCategoryTemplatesWithUndo(
    target: BudgetMonthTarget,
    category: LiveCategorySummary,
    skipped: Set<String>,
    preview: GoalTemplateOutcome,
    money: ((Long) -> String)?,
): Boolean {
    val ids = listOf(category.id)
    val edit = EditIdentity()
    val queued = budgetEdits.applyGoalTemplates(target.budgetId, target.month, true, ids, skipped, preview, target.encryptionPassword, edit)
    if (!queued) return false
    val previous = category.assignedMinor
    val applied = preview.values.firstOrNull { it.categoryId == category.id }?.budgeted ?: previous
    if (applied == previous) {
        val message = uiText(Res.string.budget_templates_applied_unchanged, named(category.name))
        transactions.showNotice(message, target.budgetId, InlineMessageKind.INFO)
        return true
    }
    val message =
        if (money == null) {
            uiText(Res.string.budget_undo_set_hidden, named(category.name))
        } else {
            uiText(Res.string.budget_templates_applied_notice, named(category.name), money(previous), money(applied))
        }
    transactions.showUndoNotice(message, target.budgetId) {
        budgetQueue.undoEdit(target.budgetId, edit.operationId) {
            applyMoneyMove(target, MoneyMove.SetAssigned(category.id, previous, applied), it)
        }
    }
    return true
}

/** Takes the [index]th template line out of the category's [note], offering Undo, which puts the whole note back. */
internal suspend fun TandemMobileSession.removeGoalTemplateWithUndo(
    target: BudgetMonthTarget,
    categoryId: String,
    note: String,
    index: Int,
    description: String,
): Boolean {
    val password = target.encryptionPassword
    val edit = EditIdentity()
    if (!budgetEdits.setBudgetCategoryNote(target.budgetId, categoryId, noteWithoutTemplateLine(note, index), password, edit)) return false
    transactions.showUndoNotice(uiText(Res.string.budget_template_removed_notice, description), target.budgetId) {
        budgetQueue.undoEdit(target.budgetId, edit.operationId) {
            budgetEdits.setBudgetCategoryNote(target.budgetId, categoryId, note, password, it)
        }
    }
    return true
}
