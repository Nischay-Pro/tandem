package app.tandemforactual.api.client

import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.withLock

internal suspend fun TandemApiClient.closeBudgets() =
    budgetMutex.withLock {
        copiesClosed.update { it + 1 }
        openBudgets.values.forEach { runCatching { it.close() } }
        openBudgets.clear()
        budgetUnlocks.clear()
        openBudgetsChanged()
    }

internal fun TandemApiClient.openBudgetsChanged() {
    keyedBudgets.value = openBudgets.filterValues { it.keySecret != null }.keys.toSet()
    budgetRules.update { rules -> rules.filterKeys(openBudgets::containsKey) }
}

internal fun TandemApiClient.copyRemoved(budgetId: String) = copiesRemoved.update { it + (budgetId to (it[budgetId] ?: 0) + 1) }

/** Changes whenever [budgetId]'s copy is removed or set aside, or this client's sign-in ends. */
internal fun TandemApiClient.copyChanges(budgetId: String): Pair<Int, Int?> = copiesClosed.value to copiesRemoved.value[budgetId]
