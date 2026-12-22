package app.tandemforactual.api.client

import app.tandemforactual.data.actual.MovedMoney
import app.tandemforactual.data.actual.applyBudgetTemplate
import app.tandemforactual.data.actual.copyBudgetMonth
import app.tandemforactual.data.actual.holdBudgetForNextMonth
import app.tandemforactual.data.actual.moveMoney
import app.tandemforactual.data.actual.resetBudgetHold
import app.tandemforactual.data.actual.setBudgetAmount
import app.tandemforactual.data.actual.setBudgetCarryover
import app.tandemforactual.data.actual.undoMoveMoney

suspend fun TandemApiClient.setBudgetCategoryAmount(
    budgetId: String,
    categoryId: String,
    month: String,
    amountMinor: Long,
    encryptionPassword: String?,
    idempotencyKeyOverride: String? = null,
) = editOnce(budgetId, encryptionPassword, idempotencyKeyOverride) { it.setBudgetAmount(categoryId, month, amountMinor) }

suspend fun TandemApiClient.setBudgetCategoryCarryover(
    budgetId: String,
    categoryId: String,
    month: String,
    enabled: Boolean,
    encryptionPassword: String?,
    idempotencyKeyOverride: String? = null,
) = editOnce(budgetId, encryptionPassword, idempotencyKeyOverride) { it.setBudgetCarryover(categoryId, month, enabled) }

suspend fun TandemApiClient.copyBudgetMonth(
    budgetId: String,
    month: String,
    encryptionPassword: String?,
    idempotencyKeyOverride: String? = null,
) = editOnce(budgetId, encryptionPassword, idempotencyKeyOverride) { it.copyBudgetMonth(month) }

/** The amounts [copyBudgetMonth] would write into [month], by category, read from the device's copy. */
suspend fun TandemApiClient.budgetMonthCopy(
    budgetId: String,
    month: String,
    encryptionPassword: String?,
): Map<String, Long> = call { budget(budgetId, encryptionPassword).copiedBudgets(month) }

suspend fun TandemApiClient.applyBudgetTemplate(
    budgetId: String,
    month: String,
    assignments: List<Pair<String, Long>>,
    encryptionPassword: String?,
    idempotencyKeyOverride: String? = null,
) = editOnce(budgetId, encryptionPassword, idempotencyKeyOverride) { it.applyBudgetTemplate(month, assignments) }

suspend fun TandemApiClient.holdBudgetForNextMonth(
    budgetId: String,
    month: String,
    amountMinor: Long,
    encryptionPassword: String?,
    idempotencyKeyOverride: String? = null,
) = editOnce(budgetId, encryptionPassword, idempotencyKeyOverride) { it.holdBudgetForNextMonth(month, amountMinor) }

suspend fun TandemApiClient.resetBudgetHold(
    budgetId: String,
    month: String,
    encryptionPassword: String?,
    idempotencyKeyOverride: String? = null,
) = editOnce(budgetId, encryptionPassword, idempotencyKeyOverride) { it.resetBudgetHold(month) }

suspend fun TandemApiClient.moveMoneyBetweenCategories(
    budgetId: String,
    month: String,
    fromCategoryId: String,
    toCategoryId: String,
    amountMinor: Long,
    encryptionPassword: String?,
    idempotencyKeyOverride: String? = null,
    noteAmount: String? = null,
) = editOnce(budgetId, encryptionPassword, idempotencyKeyOverride) {
    it.moveMoney(month, fromCategoryId, toCategoryId, amountMinor, noteAmount)
}

suspend fun TandemApiClient.undoMoneyMove(
    budgetId: String,
    month: String,
    moved: MovedMoney,
    encryptionPassword: String?,
    idempotencyKeyOverride: String? = null,
) = editOnce(budgetId, encryptionPassword, idempotencyKeyOverride) { it.undoMoveMoney(month, moved) }
