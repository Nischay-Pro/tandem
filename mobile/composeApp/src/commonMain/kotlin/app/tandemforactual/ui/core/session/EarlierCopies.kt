package app.tandemforactual.ui.core.session

import app.tandemforactual.api.client.EarlierBudgetCopy
import app.tandemforactual.api.client.earlierBudgetCopies
import app.tandemforactual.api.client.removeBudget
import app.tandemforactual.api.client.retireBudget
import app.tandemforactual.api.client.setAsideCopyMayHoldChanges
import app.tandemforactual.data.store.budgetsWithUnresolvedWrites
import app.tandemforactual.data.store.emptyLog
import app.tandemforactual.data.store.removeBudget
import app.tandemforactual.ui.core.session.budget.pendingBudgetMutationsFor
import app.tandemforactual.ui.core.session.budget.restoreBudgetReorderQueue

/**
 * Once [budgetId] has synced, drops this device's copies of its Actual file from before a sync reset: deleted when the
 * file is encrypted now, otherwise set aside. A copy that may hold changes Actual never got stays for the user to decide.
 * Planning records stay too: they're sealed, and may be nowhere else.
 */
internal suspend fun TandemMobileSession.dropEarlierCopies(budgetId: String) {
    val listed = budgets.mapTo(mutableSetOf()) { it.budgetId }
    // Unsent changes can wait in the queue alone, so it must be readable.
    if (budgetId !in listed || !budgetQueue.restoreBudgetReorderQueue()) return
    expectedResult {
        apiClient
            .earlierBudgetCopies(budgetId, listed)
            .filter { it.current || it.nowEncrypted }
            .filter { mayShowBudget(it.budgetId) && it.budgetId != observedBudgetId && !mayHoldUnsent(it.budgetId) }
            .forEach { dropEarlierCopy(it) }
    }
}

private suspend fun TandemMobileSession.mayHoldUnsent(budgetId: String): Boolean =
    recoverExpected({
        budgetQueue.pendingBudgetMutationsFor(budgetId).isNotEmpty() ||
            listOfNotNull(mainStorage, budgetStorage).any { budgetId in it.repository.budgetsWithUnresolvedWrites() } ||
            budgetId in vaultsWithUnsentEdits() ||
            copyOnlyChanges(budgetId, password = null)?.count != 0 ||
            apiClient.setAsideCopyMayHoldChanges(budgetId)
    }) { true }

private suspend fun TandemMobileSession.dropEarlierCopy(copy: EarlierBudgetCopy) {
    mainStorage?.repository?.removeBudget(copy.budgetId)
    mainStorage?.database?.let { database -> expectedResult { database.emptyLog() } }
    if (copy.nowEncrypted) apiClient.removeBudget(copy.budgetId) else apiClient.retireBudget(copy.budgetId)
    forgetCachedBudget(copy.budgetId)
    budgetCatalogVersion += 1
}
