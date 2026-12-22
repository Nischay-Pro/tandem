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

/** Whether [budgetId] is on the signed-in server or saved here for this sign-in. */
internal fun TandemMobileSession.hasBudget(budgetId: String): Boolean = (budgets + cachedBudgets).any { it.budgetId == budgetId }
