package app.tandemforactual.ui.core.session.budget

import app.tandemforactual.api.client.budgetMonthCopy
import app.tandemforactual.api.client.withExclusiveSession
import app.tandemforactual.ui.core.session.expectedResult

/** The amounts Copy last month would write into [month], by category; null when the device's copy can't be read. */
internal suspend fun BudgetEdits.copiedBudgets(
    budgetId: String,
    month: String,
    encryptionPassword: String?,
): Map<String, Long>? =
    expectedResult {
        host.apiClient.withExclusiveSession { host.apiClient.budgetMonthCopy(budgetId, month, encryptionPassword) }
    }.getOrNull()
