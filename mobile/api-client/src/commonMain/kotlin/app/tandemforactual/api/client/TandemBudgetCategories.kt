package app.tandemforactual.api.client

import app.tandemforactual.data.actual.CategoryDeletion
import app.tandemforactual.data.actual.createCategory
import app.tandemforactual.data.actual.createCategoryGroup
import app.tandemforactual.data.actual.deleteCategory
import app.tandemforactual.data.actual.manageCategory
import app.tandemforactual.data.actual.manageCategoryGroup
import app.tandemforactual.data.actual.renameCategory
import app.tandemforactual.data.actual.restoreCategory
import app.tandemforactual.data.actual.setCategoryNote
import app.tandemforactual.data.actual.setOrders
import kotlinx.serialization.json.JsonObject

@Suppress("UNUSED_PARAMETER")
suspend fun TandemApiClient.renameBudgetCategory(
    budgetId: String,
    categoryId: String,
    name: String,
    encryptionPassword: String?,
    idempotencyKey: String? = null,
) = edit(budgetId, encryptionPassword) { it.renameCategory(categoryId, name) }

@Suppress("UNUSED_PARAMETER")
suspend fun TandemApiClient.setBudgetCategoryNote(
    budgetId: String,
    categoryId: String,
    note: String,
    encryptionPassword: String?,
    idempotencyKey: String? = null,
) = edit(budgetId, encryptionPassword) { it.setCategoryNote(categoryId, note) }

@Suppress("UNUSED_PARAMETER")
suspend fun TandemApiClient.createBudgetCategory(
    budgetId: String,
    categoryGroupId: String,
    name: String,
    encryptionPassword: String?,
    idempotencyKey: String? = null,
): String = edit(budgetId, encryptionPassword) { it.createCategory(categoryGroupId, name) }

@Suppress("UNUSED_PARAMETER")
suspend fun TandemApiClient.createBudgetCategoryGroup(
    budgetId: String,
    name: String,
    isIncome: Boolean,
    encryptionPassword: String?,
    idempotencyKey: String? = null,
): String = edit(budgetId, encryptionPassword) { it.createCategoryGroup(name, isIncome) }

@Suppress("UNUSED_PARAMETER")
suspend fun TandemApiClient.manageBudgetCategoryGroup(
    budgetId: String,
    groupId: String,
    action: String,
    name: String?,
    targetId: String?,
    encryptionPassword: String?,
    idempotencyKey: String? = null,
) = edit(budgetId, encryptionPassword) { it.manageCategoryGroup(groupId, action, name, targetId) }

@Suppress("UNUSED_PARAMETER")
suspend fun TandemApiClient.manageBudgetCategory(
    budgetId: String,
    categoryId: String,
    action: String,
    targetId: String?,
    encryptionPassword: String?,
    targetGroupId: String? = null,
    idempotencyKey: String? = null,
) = edit(budgetId, encryptionPassword) { it.manageCategory(categoryId, action, targetId, targetGroupId) }

/** [order] holds optional `categoryGroups`, `categories` and `accounts` lists, each with `baseOrder` and `order`. */
@Suppress("UNUSED_PARAMETER")
suspend fun TandemApiClient.setBudgetOrder(
    budgetId: String,
    order: JsonObject,
    encryptionPassword: String?,
    idempotencyKey: String,
) {
    edit(budgetId, encryptionPassword) { it.setOrders(order) }
}

@Suppress("UNUSED_PARAMETER")
suspend fun TandemApiClient.deleteBudgetCategory(
    budgetId: String,
    categoryId: String,
    transferCategoryId: String?,
    encryptionPassword: String?,
    idempotencyKey: String? = null,
) = edit(budgetId, encryptionPassword) { it.deleteCategory(categoryId, transferCategoryId) }

/** Takes back a [deleteBudgetCategory] exactly, or changes nothing and fails when its category changed since. */
suspend fun TandemApiClient.restoreBudgetCategory(
    budgetId: String,
    deletion: CategoryDeletion,
    encryptionPassword: String?,
) = edit(budgetId, encryptionPassword) { it.restoreCategory(deletion) }
