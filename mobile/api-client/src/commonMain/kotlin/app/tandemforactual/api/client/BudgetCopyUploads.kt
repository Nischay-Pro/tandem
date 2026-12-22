package app.tandemforactual.api.client

/** Whether Actual has everything the device's copy holds, once a sync sent the rest; fails when it can't sync. */
suspend fun TandemApiClient.budgetCopyReachedActual(
    budgetId: String,
    password: String?,
): Boolean =
    call {
        val budget = budget(budgetId, password, download = false)
        budget.synchronize()
        budget.unsentChanges() == 0
    }
