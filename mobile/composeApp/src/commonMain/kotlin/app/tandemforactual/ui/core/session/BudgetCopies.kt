package app.tandemforactual.ui.core.session

import app.tandemforactual.data.store.readSyncState

/** When each of [budgetIds] saved here last synced, to tell copies with the same name apart; a locked vault's is unknown. */
internal suspend fun TandemMobileSession.savedCopySyncTimes(budgetIds: List<String>): Map<String, Long> {
    val storages = listOfNotNull(mainStorage, budgetStorage)
    return budgetIds
        .mapNotNull { budgetId ->
            storages.firstNotNullOfOrNull { it.repository.readSyncState(budgetId)?.lastSyncedAtEpochMs }?.let { budgetId to it }
        }.toMap()
}

/** Whether this device has a copy of [budgetId] the current sign-in may open without downloading it. */
internal fun TandemMobileSession.hasBudget(budgetId: String): Boolean = cachedBudgets.any { it.budgetId == budgetId }
