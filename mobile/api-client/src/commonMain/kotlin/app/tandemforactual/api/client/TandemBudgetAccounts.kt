package app.tandemforactual.api.client

import app.tandemforactual.data.actual.closeAccount
import app.tandemforactual.data.actual.createAccount
import app.tandemforactual.data.actual.createPayee
import app.tandemforactual.data.actual.moveAccount
import app.tandemforactual.data.actual.renameAccount
import app.tandemforactual.data.actual.reopenAccount

@Suppress("UNUSED_PARAMETER")
suspend fun TandemApiClient.createBudgetAccount(
    budgetId: String,
    name: String,
    offbudget: Boolean,
    accountGroupId: String?,
    encryptionPassword: String?,
    idempotencyKeyOverride: String? = null,
    balance: Long = 0L,
): String = edit(budgetId, encryptionPassword) { it.createAccount(name, offbudget, accountGroupId, balance) }

@Suppress("UNUSED_PARAMETER")
suspend fun TandemApiClient.closeBudgetAccount(
    budgetId: String,
    accountId: String,
    transferAccountId: String?,
    transferCategoryId: String?,
    encryptionPassword: String?,
    idempotencyKeyOverride: String? = null,
) = edit(budgetId, encryptionPassword) { it.closeAccount(accountId, transferAccountId, transferCategoryId) }

@Suppress("UNUSED_PARAMETER")
suspend fun TandemApiClient.renameBudgetAccount(
    budgetId: String,
    accountId: String,
    name: String,
    encryptionPassword: String?,
    idempotencyKeyOverride: String? = null,
) = edit(budgetId, encryptionPassword) { it.renameAccount(accountId, name) }

@Suppress("UNUSED_PARAMETER")
suspend fun TandemApiClient.reopenBudgetAccount(
    budgetId: String,
    accountId: String,
    encryptionPassword: String?,
    idempotencyKeyOverride: String? = null,
) = edit(budgetId, encryptionPassword) { it.reopenAccount(accountId) }

@Suppress("UNUSED_PARAMETER")
suspend fun TandemApiClient.moveBudgetAccount(
    budgetId: String,
    accountId: String,
    targetAccountId: String?,
    encryptionPassword: String?,
    idempotencyKeyOverride: String? = null,
) = edit(budgetId, encryptionPassword) { it.moveAccount(accountId, targetAccountId) }

@Suppress("UNUSED_PARAMETER")
suspend fun TandemApiClient.createBudgetPayee(
    budgetId: String,
    name: String,
    encryptionPassword: String?,
    idempotencyKeyOverride: String? = null,
): String = edit(budgetId, encryptionPassword) { it.createPayee(name) }
