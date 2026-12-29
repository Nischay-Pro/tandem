package app.tandemforactual.ui.core.session

import app.tandemforactual.api.client.EarlierBudgetCopy
import app.tandemforactual.api.client.earlierBudgetCopies
import app.tandemforactual.api.client.removeBudget
import app.tandemforactual.api.client.retireBudget
import app.tandemforactual.api.client.setAsideCopyMayHoldChanges
import app.tandemforactual.data.planning.PlanningCipher
import app.tandemforactual.data.planning.PlanningPlace
import app.tandemforactual.data.planning.movePlanning
import app.tandemforactual.data.store.BudgetNeed
import app.tandemforactual.data.store.SELECTED_BUDGET_PREFERENCE
import app.tandemforactual.data.store.budgetNeed
import app.tandemforactual.data.store.emptyLog
import app.tandemforactual.data.store.knownTransactionKeys
import app.tandemforactual.data.store.removeUnneededBudget
import app.tandemforactual.ui.core.session.budget.pendingBudgetMutationsFor
import app.tandemforactual.ui.core.session.budget.restoreBudgetReorderQueue

/**
 * Once [budgetId] has synced, deals with what this device keeps of its Actual file from before a sync reset. Planning
 * moves to it. An unencrypted copy is set aside, or, when the file is encrypted now, marked and asked about, as a change
 * that reached only the old sync group may be in it. A copy with something found nowhere else stays.
 */
internal suspend fun TandemMobileSession.settleEarlierCopies(budgetId: String) {
    expectedResult {
        val copies = apiClient.earlierBudgetCopies(budgetId)
        val earlier = earlierBudgets(budgetId, copies.mapTo(mutableSetOf()) { it.budgetId })
        // Before anything seals planning for the new budget with a key of its own.
        earlier.forEach { planning.keyring.carry(it, budgetId) }
        // A vault still being made can be thrown away, so nothing moves into it yet.
        if (earlierCopies.uncommittedVault == budgetId) return@expectedResult
        earlier.forEach { movePlans(it, budgetId) }
        val name = budgets.firstOrNull { it.budgetId == budgetId }?.name.orEmpty()
        copies
            .filter { it.budgetId in earlier && (it.current || it.nowEncrypted) }
            .forEach { settle(it, name) }
    }
}

/** The [candidates] the server no longer lists, once it has listed [current], that this sign-in may see and aren't in use. */
private suspend fun TandemMobileSession.earlierBudgets(
    current: String,
    candidates: Set<String>,
): Set<String> {
    if (candidates.isEmpty()) return emptySet()
    // A start straight into a budget never asks for the list.
    if (!budgetCatalogLoaded) loadBudgets()
    val listed = budgets.mapTo(mutableSetOf()) { it.budgetId }
    if (current !in listed) return emptySet()
    val chosen = preferencesStore?.read()?.get(SELECTED_BUDGET_PREFERENCE)
    return candidates.filterTo(mutableSetOf()) {
        it !in listed && it != observedBudgetId && it != chosen && mayShowBudget(it)
    }
}

/** An unencrypted copy keeps its planning in the main database; [to] may keep its own in a vault. */
private suspend fun TandemMobileSession.movePlans(
    from: String,
    to: String,
) {
    val source = mainStorage?.database ?: return
    val target = storage?.takeIf { it.budgetId == null || it.budgetId == to } ?: return
    val oldKey = planning.keyring.existingKey(from) ?: return
    val dao = source.planningRecordDao()
    if (dao.allMessages(from).isEmpty() && dao.allHistory(from).isEmpty()) return
    movePlanning(
        PlanningPlace(source, from, PlanningCipher(oldKey)),
        PlanningPlace(target.database, to, planning.keyring.cipherFor(to)),
    ) { target.repository.knownTransactionKeys(to, it) }
}

private suspend fun TandemMobileSession.settle(
    copy: EarlierBudgetCopy,
    name: String,
) {
    val id = copy.budgetId
    val need = needOf(id)
    if (!copy.nowEncrypted) {
        if (need == null) dropEarlierCopy(id, delete = false)
        return
    }
    val found = EarlierCopy(id, name, need)
    markEarlierCopy(found)
    if (need == null && mayAskAbout(id)) earlierCopies.question = found
}

/** Why [budgetId] has to stay on this device; unsent changes when that can't be checked. */
private suspend fun TandemMobileSession.needOf(budgetId: String): BudgetNeed? =
    recoverExpected({
        when {
            budgetId == observedBudgetId -> BudgetNeed.OPEN
            mayHoldChanges(budgetId) -> BudgetNeed.UNSENT
            else -> listOfNotNull(mainStorage, budgetStorage).firstNotNullOfOrNull { it.repository.budgetNeed(budgetId) }
        }
    }) { BudgetNeed.UNSENT }

private suspend fun TandemMobileSession.mayHoldChanges(budgetId: String): Boolean {
    if (budgetId in earlierCopies.holding) return true
    // Unsent changes can wait in the queue alone, so it must be readable.
    val holds =
        !budgetQueue.restoreBudgetReorderQueue() ||
            budgetQueue.pendingBudgetMutationsFor(budgetId).isNotEmpty() ||
            budgetId in vaultsWithUnsentEdits() ||
            copyOnlyChanges(budgetId, password = null)?.count != 0 ||
            apiClient.setAsideCopyMayHoldChanges(budgetId)
    if (holds) earlierCopies.holding += budgetId
    return holds
}

private suspend fun TandemMobileSession.dropEarlierCopy(
    budgetId: String,
    delete: Boolean,
) {
    val main = mainStorage ?: return
    if (!main.repository.removeUnneededBudget(budgetId)) return
    expectedResult { main.database.emptyLog() }
    if (delete) apiClient.removeBudget(budgetId) else apiClient.retireBudget(budgetId)
    forgetEarlierCopy(budgetId)
    forgetCachedBudget(budgetId)
    budgetCatalogVersion += 1
}

/** Removes the old copy unless it has to stay, checked again as something may have been written since. */
internal suspend fun TandemMobileSession.removeEarlierCopy(copy: EarlierCopy) {
    earlierCopies.question = null
    val id = copy.budgetId
    if (!mayShowBudget(id)) return
    earlierCopies.holding -= id
    val need = needOf(id)
    if (need == null) expectedResult { dropEarlierCopy(id, delete = true) } else markEarlierCopy(copy.copy(need = need))
}
