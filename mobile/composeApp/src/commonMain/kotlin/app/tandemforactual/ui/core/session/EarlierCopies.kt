package app.tandemforactual.ui.core.session

import app.tandemforactual.api.client.EarlierBudgetCopy
import app.tandemforactual.api.client.earlierBudgetCopies
import app.tandemforactual.api.client.hasDeviceCopy
import app.tandemforactual.api.client.removeBudget
import app.tandemforactual.api.client.retireBudget
import app.tandemforactual.api.client.setAsideCopyMayHoldChanges
import app.tandemforactual.data.planning.PlanningCipher
import app.tandemforactual.data.planning.PlanningPlace
import app.tandemforactual.data.planning.hasPlanning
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
        expectedResult { settleEarlierVaults(budgetId) }
        val needsVault = budgetVault != null && copies.any { it.nowEncrypted }
        // A move that fails leaves the plans where they were, which the list then says.
        earlier.forEach { expectedResult { movePlans(it, budgetId, needsVault) } }
        val name = budgets.firstOrNull { it.budgetId == budgetId }?.name.orEmpty()
        copies.filter { it.budgetId in earlier }.forEach { settle(it, name) }
    }
}

/** The [candidates] the server no longer lists, once it has listed [current], that this sign-in may see and aren't in use. */
internal suspend fun TandemMobileSession.earlierBudgets(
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

/** An unencrypted copy keeps its planning in the main database; with [needsVault], only [to]'s own vault takes it. */
private suspend fun TandemMobileSession.movePlans(
    from: String,
    to: String,
    needsVault: Boolean,
) {
    val source = mainStorage?.database ?: return
    val target = storage?.takeIf { it.budgetId == to || (it.budgetId == null && !needsVault) } ?: return
    val oldKey = planning.keyring.existingKey(from) ?: return
    val dao = source.planningRecordDao()
    if (dao.allMessages(from).isEmpty() && dao.allHistory(from).isEmpty()) return
    movePlanning(
        PlanningPlace(source, from, PlanningCipher(oldKey)),
        PlanningPlace(target.database, to) { planning.keyring.cipherFor(to) },
    ) { target.repository.knownTransactionKeys(to, it) }
}

private suspend fun TandemMobileSession.settle(
    copy: EarlierBudgetCopy,
    name: String,
) {
    val id = copy.budgetId
    val need = needOf(id)
    val found = EarlierCopy(id, name, need)
    val plansStay = mainStorage?.database?.hasPlanning(id) == true
    when {
        copy.nowEncrypted -> {
            markEarlierCopy(found)
            if (need == null && mayAskAbout(id)) earlierCopies.question = found
        }

        // Plans that couldn't move are said in the list, as nothing else would show they're still here.
        plansStay -> {
            markEarlierCopy(found)
        }

        need == null && copy.current -> {
            dropEarlierCopy(id, delete = false)
        }
    }
}

/** Why [budgetId] has to stay on this device; possibly unsent changes when that can't be checked. */
internal suspend fun TandemMobileSession.needOf(budgetId: String): BudgetNeed? =
    recoverExpected({
        when (budgetId) {
            observedBudgetId -> BudgetNeed.OPEN
            else -> deviceNeed(budgetId)
        }
    }) { BudgetNeed.MAY_BE_UNSENT }

private suspend fun TandemMobileSession.deviceNeed(budgetId: String): BudgetNeed? {
    val stored = listOfNotNull(mainStorage, budgetStorage).firstNotNullOfOrNull { it.repository.budgetNeed(budgetId) }
    if (stored == BudgetNeed.UNSENT) return stored
    return changesNeed(budgetId) ?: stored
}

/** The unsent changes [budgetId]'s copy holds, or may hold where that can't be told. */
private suspend fun TandemMobileSession.changesNeed(budgetId: String): BudgetNeed? {
    earlierCopies.holding[budgetId]?.let { return it }
    // Unsent changes can wait in the queue alone, so it must be readable.
    val need =
        when {
            !budgetQueue.restoreBudgetReorderQueue() -> BudgetNeed.MAY_BE_UNSENT
            budgetQueue.pendingBudgetMutationsFor(budgetId).isNotEmpty() -> BudgetNeed.UNSENT
            budgetId in vaultsWithUnsentEdits() -> BudgetNeed.UNSENT
            sealedWaitingCount(budgetId) > 0 -> BudgetNeed.UNSENT
            else -> copyNeed(budgetId)
        }
    need?.let { earlierCopies.holding[budgetId] = it }
    return need
}

private suspend fun TandemMobileSession.copyNeed(budgetId: String): BudgetNeed? {
    val changes = copyOnlyChanges(budgetId, password = null)
    return when {
        changes?.exact == true && changes.count > 0 -> BudgetNeed.UNSENT
        changes?.count != 0 || apiClient.setAsideCopyMayHoldChanges(budgetId) -> BudgetNeed.MAY_BE_UNSENT
        else -> null
    }
}

private suspend fun TandemMobileSession.dropEarlierCopy(
    budgetId: String,
    delete: Boolean,
) {
    val main = mainStorage ?: return
    if (!main.repository.removeUnneededBudget(budgetId)) return
    val logEmptied = main.database.emptyLog()
    if (delete) {
        check(logEmptied) { "The removed rows are still in the database log" }
        apiClient.removeBudget(budgetId)
        check(!apiClient.hasDeviceCopy(budgetId)) { "The budget copy is still here" }
    } else {
        apiClient.retireBudget(budgetId)
    }
    forgetCachedBudget(budgetId)
    // Last, so a removal stopped before here is offered again.
    forgetEarlierCopy(budgetId)
    budgetCatalogVersion += 1
}

/**
 * Removes the old copy unless it has to stay, checked again as something may have been written since. Returns why it
 * stays, or null once it's gone.
 */
internal suspend fun TandemMobileSession.removeEarlierCopy(copy: EarlierCopy): BudgetNeed? {
    earlierCopies.question = null
    val id = copy.budgetId
    if (!mayShowBudget(id)) return null
    earlierCopies.holding -= id
    val need = needOf(id)
    if (need == null) dropEarlierCopy(id, delete = true) else markEarlierCopy(copy.copy(need = need))
    return need
}
