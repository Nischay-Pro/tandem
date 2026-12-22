package app.tandemforactual.api.client

import app.tandemforactual.data.actual.setUpcomingLength

suspend fun TandemApiClient.setBudgetUpcomingLength(
    budgetId: String,
    length: String,
    encryptionPassword: String?,
) = edit(budgetId, encryptionPassword) { it.setUpcomingLength(length) }
