package app.tandemforactual.api.client

import app.tandemforactual.data.actual.GoalTemplateOutcome
import app.tandemforactual.data.actual.GoalTemplateStatus
import app.tandemforactual.data.actual.applyGoalTemplates

/** What "Apply templates" would budget for [month], from the device's copy, without changing it or [skipped] categories. */
suspend fun TandemApiClient.previewBudgetGoalTemplates(
    budgetId: String,
    month: String,
    force: Boolean,
    categoryIds: List<String>?,
    skipped: Set<String>,
    encryptionPassword: String?,
    waitingNotes: Map<String, String> = emptyMap(),
): GoalTemplateOutcome =
    call {
        budget(budgetId, encryptionPassword).goalTemplates(today(), waitingNotes) {
            it.preview(month, force, categoryIds, skipped)
        }
    }

/** Template lines that don't parse and schedules they name that don't exist, worded as Actual's check words them. */
suspend fun TandemApiClient.checkBudgetGoalTemplates(
    budgetId: String,
    encryptionPassword: String?,
    waitingNotes: Map<String, String> = emptyMap(),
): List<String> = call { budget(budgetId, encryptionPassword).goalTemplates(today(), waitingNotes) { it.check() } }

/**
 * Actual's "Apply budget templates" for [month]; [force] overwrites amounts, [categoryIds] limits it to those categories
 * and [skipped] categories are left as they are.
 */
suspend fun TandemApiClient.applyBudgetGoalTemplates(
    budgetId: String,
    month: String,
    force: Boolean,
    categoryIds: List<String>?,
    skipped: Set<String>,
    encryptionPassword: String?,
    idempotencyKeyOverride: String? = null,
): GoalTemplateOutcome {
    val budget = budget(budgetId, encryptionPassword)
    return call {
        budget.edit(today(), templatesApplied(idempotencyKeyOverride)) {
            it.applyGoalTemplates(month, force, categoryIds, budget.releaseForEdits, skipped)
        }
    }
}

/** A category's templates and how it stands against them in [month]. */
suspend fun TandemApiClient.budgetGoalTemplateStatus(
    budgetId: String,
    month: String,
    categoryId: String,
    encryptionPassword: String?,
): GoalTemplateStatus = call { budget(budgetId, encryptionPassword).goalTemplates(today()) { it.status(month, categoryId) } }
