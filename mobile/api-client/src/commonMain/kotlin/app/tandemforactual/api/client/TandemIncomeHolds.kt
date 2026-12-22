package app.tandemforactual.api.client

import app.tandemforactual.data.actual.resetIncomeCarryover

/** Stops every income category holding its money for next month, in [month] alone. */
suspend fun TandemApiClient.resetIncomeCarryover(
    budgetId: String,
    month: String,
    encryptionPassword: String?,
    idempotencyKeyOverride: String? = null,
) = editOnce(budgetId, encryptionPassword, idempotencyKeyOverride) { it.resetIncomeCarryover(month) }
