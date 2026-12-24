package app.tandemforactual.ui.core.session.budget

import app.tandemforactual.api.client.budgetGoalTemplateStatus
import app.tandemforactual.api.client.checkBudgetGoalTemplates
import app.tandemforactual.api.client.previewBudgetGoalTemplates
import app.tandemforactual.data.actual.GoalTemplateOutcome
import app.tandemforactual.data.actual.GoalTemplateStatus
import app.tandemforactual.ui.core.AMOUNT_MINOR_FIELD
import app.tandemforactual.ui.core.ASSIGNMENTS_FIELD
import app.tandemforactual.ui.core.CATEGORY_IDS_FIELD
import app.tandemforactual.ui.core.CATEGORY_ID_FIELD
import app.tandemforactual.ui.core.FORCE_FIELD
import app.tandemforactual.ui.core.MONTH_FIELD
import app.tandemforactual.ui.core.SKIPPED_CATEGORY_IDS_FIELD
import app.tandemforactual.ui.core.session.BudgetReorderKind
import app.tandemforactual.ui.core.session.EditIdentity
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * Queues Actual's "Apply budget templates" for [month], or with [force] "Overwrite with budget templates". The device's
 * own [preview] is shown until Actual has the change; the templates are worked out again when the edit is sent, still
 * leaving [skipped] categories alone.
 */
internal suspend fun BudgetEdits.applyGoalTemplates(
    budgetId: String,
    month: String,
    force: Boolean,
    categoryIds: List<String>?,
    skipped: Set<String>,
    preview: GoalTemplateOutcome,
    encryptionPassword: String?,
    identity: EditIdentity = EditIdentity(),
): Boolean =
    queue.enqueueOfflineBudgetMutation(
        budgetId,
        BudgetReorderKind.APPLY_GOAL_TEMPLATES,
        month,
        "budget-$month",
        buildJsonObject {
            put(MONTH_FIELD, month)
            put(FORCE_FIELD, force)
            categoryIds?.let { ids -> put(CATEGORY_IDS_FIELD, JsonArray(ids.map(::JsonPrimitive))) }
            if (skipped.isNotEmpty()) put(SKIPPED_CATEGORY_IDS_FIELD, JsonArray(skipped.sorted().map(::JsonPrimitive)))
            put(
                ASSIGNMENTS_FIELD,
                JsonArray(
                    preview.values.map { value ->
                        buildJsonObject {
                            put(CATEGORY_ID_FIELD, value.categoryId)
                            put(AMOUNT_MINOR_FIELD, value.budgeted)
                        }
                    },
                ),
            )
        },
        encryptionPassword,
        identity = identity,
    )

/**
 * What applying templates to [month] would budget, from the device's copy, leaving [skipped] categories alone; null when
 * the budget can't be read. [waitingNotes] are category notes still waiting to sync, by category id.
 */
internal suspend fun BudgetEdits.previewGoalTemplates(
    budgetId: String,
    month: String,
    force: Boolean,
    categoryIds: List<String>?,
    skipped: Set<String>,
    encryptionPassword: String?,
    waitingNotes: Map<String, String> = emptyMap(),
): GoalTemplateOutcome? =
    try {
        host.apiClient.previewBudgetGoalTemplates(budgetId, month, force, categoryIds, skipped, encryptionPassword, waitingNotes)
    } catch (error: CancellationException) {
        throw error
    } catch (_: Exception) {
        null
    }

/** Template lines Actual would flag, from the device's copy. */
internal suspend fun BudgetEdits.checkGoalTemplates(
    budgetId: String,
    encryptionPassword: String?,
    waitingNotes: Map<String, String> = emptyMap(),
): List<String> =
    try {
        host.apiClient.checkBudgetGoalTemplates(budgetId, encryptionPassword, waitingNotes)
    } catch (error: CancellationException) {
        throw error
    } catch (_: Exception) {
        emptyList()
    }

/** A category's templates and how it stands against them, from the device's copy; null when it can't be read. */
internal suspend fun BudgetEdits.goalTemplateStatus(
    budgetId: String,
    month: String,
    categoryId: String,
    encryptionPassword: String?,
): GoalTemplateStatus? =
    try {
        host.apiClient.budgetGoalTemplateStatus(budgetId, month, categoryId, encryptionPassword)
    } catch (error: CancellationException) {
        throw error
    } catch (_: Exception) {
        null
    }
