package app.tandemforactual.ui.core.session.budget

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import app.tandemforactual.api.client.TandemApiException
import app.tandemforactual.api.client.createBudgetCategory
import app.tandemforactual.api.client.createBudgetCategoryGroup
import app.tandemforactual.api.client.deleteBudgetCategory
import app.tandemforactual.api.client.manageBudgetCategory
import app.tandemforactual.api.client.manageBudgetCategoryGroup
import app.tandemforactual.api.client.renameBudgetCategory
import app.tandemforactual.api.client.restoreBudgetCategory
import app.tandemforactual.data.actual.CategoryDeletion
import app.tandemforactual.ui.core.CATEGORY_RESTORE_UNAVAILABLE_ERROR_CODE
import app.tandemforactual.ui.core.MAX_NAME_LENGTH
import app.tandemforactual.ui.core.RENAME_ACTION
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.HttpStatus
import app.tandemforactual.ui.core.session.budget.BudgetEditQueue
import app.tandemforactual.ui.core.session.budget.BudgetEdits
import app.tandemforactual.ui.core.session.categoryVisibilityKey
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_category_create_failed
import app.tandemforactual.ui.generated.resources.session_category_delete_failed
import app.tandemforactual.ui.generated.resources.session_category_group_create_failed
import app.tandemforactual.ui.generated.resources.session_category_group_name_invalid
import app.tandemforactual.ui.generated.resources.session_category_group_name_required
import app.tandemforactual.ui.generated.resources.session_category_group_update_failed
import app.tandemforactual.ui.generated.resources.session_category_name_required
import app.tandemforactual.ui.generated.resources.session_category_name_too_long
import app.tandemforactual.ui.generated.resources.session_category_rename_failed
import app.tandemforactual.ui.generated.resources.session_category_restore_failed
import app.tandemforactual.ui.generated.resources.session_category_update_failed

internal suspend fun BudgetEdits.renameBudgetCategory(
    budgetId: String,
    categoryId: String,
    name: String,
    encryptionPassword: String?,
    idempotencyKey: String? = null,
): Boolean {
    val cleanName = name.trim()
    if (cleanName.isBlank()) {
        host.feedback.budgetActionMessage = uiText(Res.string.session_category_name_required)
        return false
    }
    if (cleanName.length > MAX_NAME_LENGTH) {
        host.feedback.budgetActionMessage = uiText(Res.string.session_category_name_too_long)
        return false
    }
    return host.feedback.performBudgetAction(budgetId, encryptionPassword, uiText(Res.string.session_category_rename_failed)) {
        host.apiClient.renameBudgetCategory(budgetId, categoryId, cleanName, encryptionPassword, idempotencyKey)
    }
}

internal suspend fun BudgetEdits.createBudgetCategory(
    budgetId: String,
    name: String,
    categoryGroupId: String,
    encryptionPassword: String?,
    idempotencyKey: String? = null,
): String? {
    val cleanName = name.trim()
    if (cleanName.isBlank()) {
        host.feedback.budgetActionMessage = uiText(Res.string.session_category_name_required)
        return null
    }
    if (cleanName.length > MAX_NAME_LENGTH) {
        host.feedback.budgetActionMessage = uiText(Res.string.session_category_name_too_long)
        return null
    }
    var categoryId: String? = null
    val created =
        host.feedback.performBudgetAction(budgetId, encryptionPassword, uiText(Res.string.session_category_create_failed)) {
            categoryId = host.apiClient.createBudgetCategory(budgetId, categoryGroupId, cleanName, encryptionPassword, idempotencyKey)
        }
    return categoryId.takeIf { created || host.feedback.budgetActionWasAppliedButRefreshFailed }
}

internal suspend fun BudgetEdits.createBudgetCategoryGroup(
    budgetId: String,
    name: String,
    isIncome: Boolean,
    encryptionPassword: String?,
    idempotencyKey: String? = null,
): String? {
    val cleanName = name.trim()
    if (cleanName.isBlank() || cleanName.length > MAX_NAME_LENGTH) {
        host.feedback.budgetActionMessage = uiText(Res.string.session_category_group_name_invalid)
        return null
    }
    var groupId: String? = null
    val created =
        host.feedback.performBudgetAction(budgetId, encryptionPassword, uiText(Res.string.session_category_group_create_failed)) {
            groupId = host.apiClient.createBudgetCategoryGroup(budgetId, cleanName, isIncome, encryptionPassword, idempotencyKey)
        }
    return groupId.takeIf { created || host.feedback.budgetActionWasAppliedButRefreshFailed }
}

internal suspend fun BudgetEdits.manageBudgetCategoryGroup(
    budgetId: String,
    groupId: String,
    action: String,
    name: String?,
    targetId: String?,
    encryptionPassword: String?,
    idempotencyKey: String? = null,
): Boolean {
    if (action == RENAME_ACTION && name.isNullOrBlank()) {
        host.feedback.budgetActionMessage = uiText(Res.string.session_category_group_name_required)
        return false
    }
    return host.feedback.performBudgetAction(budgetId, encryptionPassword, uiText(Res.string.session_category_group_update_failed)) {
        host.apiClient.manageBudgetCategoryGroup(budgetId, groupId, action, name?.trim(), targetId, encryptionPassword, idempotencyKey)
    }
}

internal suspend fun BudgetEdits.manageBudgetCategory(
    budgetId: String,
    categoryId: String,
    action: String,
    targetId: String?,
    encryptionPassword: String?,
    targetGroupId: String? = null,
    idempotencyKey: String? = null,
): Boolean =
    host.feedback.performBudgetAction(budgetId, encryptionPassword, uiText(Res.string.session_category_update_failed)) {
        host.apiClient.manageBudgetCategory(budgetId, categoryId, action, targetId, encryptionPassword, targetGroupId, idempotencyKey)
    }

internal suspend fun BudgetEdits.deleteBudgetCategory(
    budgetId: String,
    categoryId: String,
    transferCategoryId: String?,
    encryptionPassword: String?,
    idempotencyKey: String? = null,
): Boolean {
    var deletion: CategoryDeletion? = null
    val deleted =
        host.feedback.performBudgetAction(budgetId, encryptionPassword, uiText(Res.string.session_category_delete_failed)) {
            deletion = host.apiClient.deleteBudgetCategory(budgetId, categoryId, transferCategoryId, encryptionPassword, idempotencyKey)
        }
    deletion?.let { categoryDeletions[categoryVisibilityKey(budgetId, categoryId)] = it }
    return deleted
}

/** Takes back this device's delete of the category exactly, using what the delete wrote; false when it can't. */
internal suspend fun BudgetEdits.restoreBudgetCategory(
    budgetId: String,
    categoryId: String,
    encryptionPassword: String?,
): Boolean {
    val key = categoryVisibilityKey(budgetId, categoryId)
    val deletion = categoryDeletions[key]
    val restored =
        host.feedback.performBudgetAction(budgetId, encryptionPassword, uiText(Res.string.session_category_restore_failed)) {
            val record = deletion ?: throw TandemApiException(CATEGORY_RESTORE_UNAVAILABLE_ERROR_CODE, HttpStatus.UNPROCESSABLE_CONTENT)
            host.apiClient.restoreBudgetCategory(budgetId, record, encryptionPassword)
        }
    if (restored) categoryDeletions.remove(key)
    return restored
}
