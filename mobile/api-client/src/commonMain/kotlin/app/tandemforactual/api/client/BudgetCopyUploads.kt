package app.tandemforactual.api.client

import app.tandemforactual.data.store.reasonFor

/**
 * Whether Actual has everything the device's copy holds, once a sync sent the rest; fails when it can't sync. Always false
 * while the budget is read-only, since a sync then only receives.
 */
suspend fun TandemApiClient.budgetCopyReachedActual(
    budgetId: String,
    password: String?,
): Boolean =
    call {
        val budget = budget(budgetId, password, download = false)
        val writable = budget.isWritable()
        budget.synchronize()
        writable && budget.isWritable() && budget.unsentChanges() == 0
    }

/**
 * Whether [unsentBudgetChanges] counts only changes Actual lacks. A copy saved by an earlier version counts all of its own
 * until a sync confirms them, and one of a budget reset on the server never gets that far.
 */
suspend fun TandemApiClient.unsentChangesAreExact(
    budgetId: String,
    password: String?,
): Boolean =
    call {
        val budget = budget(budgetId, password, download = false)
        budget.locked { budget.confirmedThrough() } != null
    }

private suspend fun ActualDirectBudget.isWritable(): Boolean = writeLock.reasonFor(groupId) == null
