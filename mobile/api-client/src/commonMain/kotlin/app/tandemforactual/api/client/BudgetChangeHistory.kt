package app.tandemforactual.api.client

import app.tandemforactual.data.actual.ChangeSet

/** The budget's recent edits, and which device id is this one so the list can say "This device". */
data class BudgetChangeHistory(
    val deviceNode: String,
    val changes: List<ChangeSet>,
)

suspend fun TandemApiClient.budgetChangeHistory(
    budgetId: String,
    encryptionPassword: String?,
): BudgetChangeHistory =
    call {
        val budget = budget(budgetId, encryptionPassword)
        BudgetChangeHistory(budget.deviceNode, budget.changeHistory(CHANGE_HISTORY_LIMIT))
    }

/** [budgetChangeHistory] from the device's copy alone, without asking Actual. */
suspend fun TandemApiClient.deviceChangeHistory(
    budgetId: String,
    encryptionPassword: String?,
): BudgetChangeHistory =
    call {
        val budget = budget(budgetId, encryptionPassword, download = false)
        BudgetChangeHistory(budget.deviceNode, budget.deviceChangeHistory(CHANGE_HISTORY_LIMIT))
    }

/** Brings Actual's newer changes to the device's copy, failing when they couldn't be fetched. */
suspend fun TandemApiClient.fetchBudgetChanges(
    budgetId: String,
    encryptionPassword: String?,
) = call { budget(budgetId, encryptionPassword).sync() }

private const val CHANGE_HISTORY_LIMIT = 60
