package app.tandemforactual.ui.core.session.budget

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.BudgetReorderKind
import app.tandemforactual.ui.core.session.budget.BudgetEditQueue
import app.tandemforactual.ui.core.session.budget.BudgetEdits
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_assigned_too_large
import app.tandemforactual.ui.generated.resources.session_move_money_invalid
import app.tandemforactual.ui.generated.resources.session_template_invalid
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

internal suspend fun BudgetEdits.setBudgetCategoryAmount(
    budgetId: String,
    categoryId: String,
    month: String,
    amountMinor: Long,
    encryptionPassword: String?,
): Boolean {
    if (amountMinor !in -JS_MAX_SAFE_INTEGER..JS_MAX_SAFE_INTEGER) {
        host.feedback.budgetActionMessage = uiText(Res.string.session_assigned_too_large)
        return false
    }
    return queue.enqueueOfflineBudgetMutation(
        budgetId,
        BudgetReorderKind.SET_CATEGORY_AMOUNT,
        categoryId,
        "budget-$month",
        buildJsonObject {
            put("month", month)
            put("amountMinor", amountMinor)
        },
        encryptionPassword,
    )
}

internal suspend fun BudgetEdits.setBudgetCategoryCarryover(
    budgetId: String,
    categoryId: String,
    month: String,
    enabled: Boolean,
    encryptionPassword: String?,
): Boolean =
    queue.enqueueOfflineBudgetMutation(
        budgetId,
        BudgetReorderKind.SET_CATEGORY_CARRYOVER,
        categoryId,
        "budget-$month",
        buildJsonObject {
            put("month", month)
            put("enabled", enabled)
        },
        encryptionPassword,
    )

internal suspend fun BudgetEdits.copyBudgetMonth(
    budgetId: String,
    month: String,
    encryptionPassword: String?,
): Boolean =
    queue.enqueueOfflineBudgetMutation(
        budgetId,
        BudgetReorderKind.COPY_BUDGET_MONTH,
        month,
        "budget-$month",
        buildJsonObject { put("month", month) },
        encryptionPassword,
    )

internal suspend fun BudgetEdits.applyBudgetTemplate(
    budgetId: String,
    month: String,
    assignments: List<Pair<String, Long>>,
    encryptionPassword: String?,
): Boolean {
    if (assignments.isEmpty() || assignments.size > MAX_TEMPLATE_CATEGORIES || assignments.any { it.second < 0L }) {
        host.feedback.budgetActionMessage = uiText(Res.string.session_template_invalid)
        return false
    }
    return queue.enqueueOfflineBudgetMutation(
        budgetId,
        BudgetReorderKind.APPLY_BUDGET_TEMPLATE,
        month,
        "budget-$month",
        buildJsonObject {
            put("month", month)
            put(
                "assignments",
                JsonArray(
                    assignments.map { (categoryId, amountMinor) ->
                        buildJsonObject {
                            put("categoryId", categoryId)
                            put("amountMinor", amountMinor)
                        }
                    },
                ),
            )
        },
        encryptionPassword,
    )
}

internal suspend fun BudgetEdits.holdBudgetForNextMonth(
    budgetId: String,
    month: String,
    amountMinor: Long,
    encryptionPassword: String?,
): Boolean =
    queue.enqueueOfflineBudgetMutation(
        budgetId,
        BudgetReorderKind.HOLD_BUDGET_NEXT_MONTH,
        month,
        "budget-$month",
        buildJsonObject {
            put("month", month)
            put("amountMinor", amountMinor)
        },
        encryptionPassword,
    )

internal suspend fun BudgetEdits.resetBudgetHold(
    budgetId: String,
    month: String,
    encryptionPassword: String?,
): Boolean =
    queue.enqueueOfflineBudgetMutation(
        budgetId,
        BudgetReorderKind.RESET_BUDGET_HOLD,
        month,
        "budget-$month",
        buildJsonObject { put("month", month) },
        encryptionPassword,
    )

internal suspend fun BudgetEdits.moveBudgetMoney(
    budgetId: String,
    month: String,
    fromCategoryId: String,
    toCategoryId: String,
    amountMinor: Long,
    encryptionPassword: String?,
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
            put("month", month)
            put("fromCategoryId", fromCategoryId)
            put("toCategoryId", toCategoryId)
            put("amountMinor", amountMinor)
        },
        encryptionPassword,
    )
}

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
        buildJsonObject { put("type", type) },
        encryptionPassword,
    )

/** Actual runs on JavaScript, which keeps whole numbers exact only up to `Number.MAX_SAFE_INTEGER`. */
private const val JS_MAX_SAFE_INTEGER = 9_007_199_254_740_991L

private const val MAX_TEMPLATE_CATEGORIES = 500
