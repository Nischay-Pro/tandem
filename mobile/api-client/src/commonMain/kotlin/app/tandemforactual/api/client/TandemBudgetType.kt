package app.tandemforactual.api.client

import app.tandemforactual.data.actual.setBudgetType

suspend fun TandemApiClient.setBudgetType(
    budgetId: String,
    type: String,
    encryptionPassword: String?,
    idempotencyKeyOverride: String? = null,
) = editOnce(budgetId, encryptionPassword, idempotencyKeyOverride) { it.setBudgetType(type) }
