package app.tandemforactual.ui.core.session.budget

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import app.tandemforactual.data.actual.MovedMoney
import app.tandemforactual.ui.core.AMOUNT_MINOR_FIELD
import app.tandemforactual.ui.core.ASSIGNMENTS_FIELD
import app.tandemforactual.ui.core.CATEGORY_IDS_FIELD
import app.tandemforactual.ui.core.CATEGORY_ID_FIELD
import app.tandemforactual.ui.core.ENABLED_FIELD
import app.tandemforactual.ui.core.FROM_CATEGORY_ID_FIELD
import app.tandemforactual.ui.core.MAX_BUDGET_TEMPLATE_ASSIGNMENTS
import app.tandemforactual.ui.core.MONTH_FIELD
import app.tandemforactual.ui.core.NOTE_AMOUNT_FIELD
import app.tandemforactual.ui.core.TO_BUDGET_ID
import app.tandemforactual.ui.core.TO_CATEGORY_ID_FIELD
import app.tandemforactual.ui.core.TYPE_FIELD
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.BudgetReorderKind
import app.tandemforactual.ui.core.session.EditIdentity
import app.tandemforactual.ui.core.session.budget.BudgetEditQueue
import app.tandemforactual.ui.core.session.budget.BudgetEdits
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_assigned_too_large
import app.tandemforactual.ui.generated.resources.session_move_money_invalid
import app.tandemforactual.ui.generated.resources.session_template_invalid
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

internal suspend fun BudgetEdits.setBudgetCategoryAmount(
    budgetId: String,
    categoryId: String,
    month: String,
    amountMinor: Long,
    encryptionPassword: String?,
    identity: EditIdentity = EditIdentity(),
): Boolean {
    if (amountMinor !in -ACTUAL_MAX_SAFE_AMOUNT..ACTUAL_MAX_SAFE_AMOUNT) {
        host.feedback.budgetActionMessage = uiText(Res.string.session_assigned_too_large)
        return false
    }
    return queue.enqueueOfflineBudgetMutation(
        budgetId,
        BudgetReorderKind.SET_CATEGORY_AMOUNT,
        categoryId,
        "budget-$month",
        buildJsonObject {
            put(MONTH_FIELD, month)
            put(AMOUNT_MINOR_FIELD, amountMinor)
        },
        encryptionPassword,
        identity = identity,
    )
}

/** Sets a category's rollover; [resetsHold] first releases the month's hold when turning it on, as Actual's income menu does. */
internal suspend fun BudgetEdits.setBudgetCategoryCarryover(
    budgetId: String,
    categoryId: String,
    month: String,
    enabled: Boolean,
    encryptionPassword: String?,
    resetsHold: Boolean = false,
): Boolean {
    if (enabled && resetsHold && !resetBudgetHold(budgetId, month, encryptionPassword)) return false
    return queue.enqueueOfflineBudgetMutation(
        budgetId,
        BudgetReorderKind.SET_CATEGORY_CARRYOVER,
        categoryId,
        "budget-$month",
        buildJsonObject {
            put(MONTH_FIELD, month)
            put(ENABLED_FIELD, enabled)
        },
        encryptionPassword,
    )
}

/** Queues Copy last month; [categoryIds] are the categories it writes, for showing the month before it syncs. */
internal suspend fun BudgetEdits.copyBudgetMonth(
    budgetId: String,
    month: String,
    encryptionPassword: String?,
    categoryIds: Set<String> = emptySet(),
): Boolean =
    queue.enqueueOfflineBudgetMutation(
        budgetId,
        BudgetReorderKind.COPY_BUDGET_MONTH,
        month,
        "budget-$month",
        buildJsonObject {
            put(MONTH_FIELD, month)
            put(CATEGORY_IDS_FIELD, JsonArray(categoryIds.map(::JsonPrimitive)))
        },
        encryptionPassword,
    )

internal suspend fun BudgetEdits.applyBudgetTemplate(
    budgetId: String,
    month: String,
    assignments: List<Pair<String, Long>>,
    encryptionPassword: String?,
): Boolean {
    if (assignments.isEmpty() || assignments.size > MAX_BUDGET_TEMPLATE_ASSIGNMENTS || assignments.any { it.second < 0L }) {
        host.feedback.budgetActionMessage = uiText(Res.string.session_template_invalid)
        return false
    }
    return queue.enqueueOfflineBudgetMutation(
        budgetId,
        BudgetReorderKind.APPLY_BUDGET_TEMPLATE,
        month,
        "budget-$month",
        buildJsonObject {
            put(MONTH_FIELD, month)
            put(ASSIGNMENTS_FIELD, assignmentsJson(assignments))
        },
        encryptionPassword,
    )
}

internal suspend fun BudgetEdits.holdBudgetForNextMonth(
    budgetId: String,
    month: String,
    amountMinor: Long,
    encryptionPassword: String?,
    identity: EditIdentity = EditIdentity(),
): Boolean =
    queue.enqueueOfflineBudgetMutation(
        budgetId,
        BudgetReorderKind.HOLD_BUDGET_NEXT_MONTH,
        month,
        "budget-$month",
        buildJsonObject {
            put(MONTH_FIELD, month)
            put(AMOUNT_MINOR_FIELD, amountMinor)
        },
        encryptionPassword,
        identity = identity,
    )

internal suspend fun BudgetEdits.resetBudgetHold(
    budgetId: String,
    month: String,
    encryptionPassword: String?,
    identity: EditIdentity = EditIdentity(),
): Boolean =
    queue.enqueueOfflineBudgetMutation(
        budgetId,
        BudgetReorderKind.RESET_BUDGET_HOLD,
        month,
        "budget-$month",
        buildJsonObject { put(MONTH_FIELD, month) },
        encryptionPassword,
        identity = identity,
    )

/** Stops every income category holding its money for next month, in [month] alone, as Actual's menu does. */
internal suspend fun BudgetEdits.disableAutoHold(
    budgetId: String,
    month: String,
    encryptionPassword: String?,
): Boolean =
    queue.enqueueOfflineBudgetMutation(
        budgetId,
        BudgetReorderKind.RESET_INCOME_CARRYOVER,
        month,
        "budget-$month",
        buildJsonObject { put(MONTH_FIELD, month) },
        encryptionPassword,
    )

internal suspend fun BudgetEdits.moveBudgetMoney(
    budgetId: String,
    month: String,
    fromCategoryId: String,
    toCategoryId: String,
    amountMinor: Long,
    encryptionPassword: String?,
    noteAmount: String? = null,
    identity: EditIdentity = EditIdentity(),
): Boolean {
    if (fromCategoryId == toCategoryId || amountMinor <= 0L) {
        host.feedback.budgetActionMessage = uiText(Res.string.session_move_money_invalid)
        return false
    }
    return queue.enqueueOfflineBudgetMutation(
        budgetId,
        BudgetReorderKind.MOVE_BUDGET_MONEY,
        "$fromCategoryId:$toCategoryId",
        "budget-$month",
        buildJsonObject {
            put(MONTH_FIELD, month)
            put(FROM_CATEGORY_ID_FIELD, fromCategoryId)
            put(TO_CATEGORY_ID_FIELD, toCategoryId)
            put(AMOUNT_MINOR_FIELD, amountMinor)
            noteAmount?.let { put(NOTE_AMOUNT_FIELD, it) }
        },
        encryptionPassword,
        identity = identity,
    )
}

/**
 * Queues the undo of [moved], which flows back from its destination to its source: each category gets back exactly what
 * it had assigned before, so it can't be refused for what's available now. To budget has no assigned amount to restore.
 */
internal suspend fun BudgetEdits.undoBudgetMoneyMove(
    budgetId: String,
    month: String,
    moved: MovedMoney,
    encryptionPassword: String?,
    identity: EditIdentity = EditIdentity(),
): Boolean =
    queue.enqueueOfflineBudgetMutation(
        budgetId,
        BudgetReorderKind.MOVE_BUDGET_MONEY,
        "${moved.toCategoryId}:${moved.fromCategoryId}",
        "budget-$month",
        buildJsonObject {
            put(MONTH_FIELD, month)
            put(FROM_CATEGORY_ID_FIELD, moved.toCategoryId)
            put(TO_CATEGORY_ID_FIELD, moved.fromCategoryId)
            put(AMOUNT_MINOR_FIELD, moved.amount)
            moved.noteAmount?.let { put(NOTE_AMOUNT_FIELD, it) }
            put(
                ASSIGNMENTS_FIELD,
                assignmentsJson(
                    listOf(moved.fromCategoryId to moved.fromAssigned, moved.toCategoryId to moved.toAssigned)
                        .filter { it.first != TO_BUDGET_ID },
                ),
            )
        },
        encryptionPassword,
        identity = identity,
    )

internal suspend fun BudgetEdits.setBudgetType(
    budgetId: String,
    type: String,
    encryptionPassword: String?,
): Boolean =
    queue.enqueueOfflineBudgetMutation(
        budgetId,
        BudgetReorderKind.SET_BUDGET_TYPE,
        "budget-type",
        "budget-type",
        buildJsonObject { put(TYPE_FIELD, type) },
        encryptionPassword,
    )

private fun assignmentsJson(assignments: List<Pair<String, Long>>) =
    JsonArray(
        assignments.map { (categoryId, amountMinor) ->
            buildJsonObject {
                put(CATEGORY_ID_FIELD, categoryId)
                put(AMOUNT_MINOR_FIELD, amountMinor)
            }
        },
    )

/** Actual's `MAX_SAFE_NUMBER`, 2^51 − 1: its `safeNumber` refuses any amount beyond it. */
private const val ACTUAL_MAX_SAFE_AMOUNT = 2_251_799_813_685_247L
