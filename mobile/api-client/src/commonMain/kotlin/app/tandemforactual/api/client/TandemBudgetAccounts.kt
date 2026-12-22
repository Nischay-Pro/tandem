package app.tandemforactual.api.client

import app.tandemforactual.data.actual.closeAccount
import app.tandemforactual.data.actual.createAccount
import app.tandemforactual.data.actual.createPayee
import app.tandemforactual.data.actual.moveAccount
import app.tandemforactual.data.actual.renameAccount
import app.tandemforactual.data.actual.reopenAccount

suspend fun TandemApiClient.createBudgetAccount(
    budgetId: String,
    name: String,
    offbudget: Boolean,
    accountGroupId: String?,
    encryptionPassword: String?,
    idempotencyKeyOverride: String? = null,
    balance: Long = 0L,
): String =
    edit(budgetId, encryptionPassword, createdId(idempotencyKeyOverride)) {
        it.createAccount(name, offbudget, accountGroupId, balance)
    }

suspend fun TandemApiClient.closeBudgetAccount(
    budgetId: String,
    accountId: String,
    transferAccountId: String?,
    transferCategoryId: String?,
    encryptionPassword: String?,
    idempotencyKeyOverride: String? = null,
) = editOnce(budgetId, encryptionPassword, idempotencyKeyOverride) { it.closeAccount(accountId, transferAccountId, transferCategoryId) }

suspend fun TandemApiClient.renameBudgetAccount(
    budgetId: String,
    accountId: String,
    name: String,
    encryptionPassword: String?,
    idempotencyKeyOverride: String? = null,
) = editOnce(budgetId, encryptionPassword, idempotencyKeyOverride) { it.renameAccount(accountId, name) }

suspend fun TandemApiClient.reopenBudgetAccount(
    budgetId: String,
    accountId: String,
    encryptionPassword: String?,
    idempotencyKeyOverride: String? = null,
) = editOnce(budgetId, encryptionPassword, idempotencyKeyOverride) { it.reopenAccount(accountId) }

suspend fun TandemApiClient.moveBudgetAccount(
    budgetId: String,
    accountId: String,
    targetAccountId: String?,
    encryptionPassword: String?,
    idempotencyKeyOverride: String? = null,
) = editOnce(budgetId, encryptionPassword, idempotencyKeyOverride) { it.moveAccount(accountId, targetAccountId) }

suspend fun TandemApiClient.createBudgetPayee(
    budgetId: String,
    name: String,
    encryptionPassword: String?,
    idempotencyKeyOverride: String? = null,
): String = edit(budgetId, encryptionPassword, createdId(idempotencyKeyOverride)) { it.createPayee(name) }
