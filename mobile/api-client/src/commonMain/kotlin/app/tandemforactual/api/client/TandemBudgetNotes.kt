package app.tandemforactual.api.client

import app.tandemforactual.data.actual.setAccountNote
import app.tandemforactual.data.actual.setCategoryGroupNote
import app.tandemforactual.data.actual.setMonthNote

suspend fun TandemApiClient.setBudgetCategoryGroupNote(
    budgetId: String,
    groupId: String,
    note: String,
    encryptionPassword: String?,
    idempotencyKey: String? = null,
) = editOnce(budgetId, encryptionPassword, idempotencyKey) { it.setCategoryGroupNote(groupId, note) }

suspend fun TandemApiClient.setBudgetAccountNote(
    budgetId: String,
    accountId: String,
    note: String,
    encryptionPassword: String?,
    idempotencyKey: String? = null,
) = editOnce(budgetId, encryptionPassword, idempotencyKey) { it.setAccountNote(accountId, note) }

suspend fun TandemApiClient.setBudgetMonthNote(
    budgetId: String,
    month: String,
    note: String,
    encryptionPassword: String?,
    idempotencyKey: String? = null,
) = editOnce(budgetId, encryptionPassword, idempotencyKey) { it.setMonthNote(month, note) }
