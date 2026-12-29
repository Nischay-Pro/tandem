package app.tandemforactual.ui.core.session

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.tandemforactual.api.client.EarlierBudgetCopy
import app.tandemforactual.api.client.earlierBudgetCopies
import app.tandemforactual.api.client.openFileId
import app.tandemforactual.api.client.removeBudget
import app.tandemforactual.api.client.retireBudget
import app.tandemforactual.api.client.setAsideCopyMayHoldChanges
import app.tandemforactual.data.planning.PlanningCipher
import app.tandemforactual.data.planning.movePlanning
import app.tandemforactual.data.store.SELECTED_BUDGET_PREFERENCE
import app.tandemforactual.data.store.budgetsWithUnresolvedWrites
import app.tandemforactual.data.store.emptyLog
import app.tandemforactual.data.store.removeUnneededBudget
import app.tandemforactual.data.store.stillNeedsBudget
import app.tandemforactual.ui.core.session.budget.pendingBudgetMutationsFor
import app.tandemforactual.ui.core.session.budget.restoreBudgetReorderQueue

private const val FILE_PREFIX = "internal:budget-file:"
private const val KEPT_PREFIX = "internal:kept-earlier-copy:"

/** An old, unencrypted copy of the budget now called [name], which the person decides about. */
internal data class EarlierCopyQuestion(
    val budgetId: String,
    val name: String,
)

internal class EarlierCopyState {
    var question by mutableStateOf<EarlierCopyQuestion?>(null)

    /** Copies found to hold something, so their changes aren't counted again at every sync. */
    val holding = mutableSetOf<String>()
}

/**
 * Once [budgetId] has synced, deals with what this device keeps of its Actual file from before a sync reset. Planning
 * moves to it. An unencrypted copy is set aside, or asked about when the file is encrypted now, as a change that reached
 * only the old sync group may be in it. A copy with something Actual never got stays as it is.
 */
internal suspend fun TandemMobileSession.settleEarlierCopies(budgetId: String) {
    val store = preferencesStore ?: return
    expectedResult {
        val fileId = apiClient.openFileId(budgetId) ?: return@expectedResult
        store.putValue(FILE_PREFIX + budgetId, fileId)
        val copies = apiClient.earlierBudgetCopies(budgetId, budgets.mapTo(mutableSetOf()) { it.budgetId })
        // An encrypted copy can't say which file it holds, so what each synced budget held is noted.
        val noted = store.read().filter { it.key.startsWith(FILE_PREFIX) && it.value == fileId }.keys
        val candidates = copies.map { it.budgetId } + noted.map { it.removePrefix(FILE_PREFIX) } - budgetId
        val earlier = earlierBudgets(budgetId, candidates.toSet())
        earlier.forEach { carryPlanning(it, budgetId) }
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
    if (!budgetCatalogLoaded || current !in listed) return emptySet()
    val chosen = preferencesStore?.read()?.get(SELECTED_BUDGET_PREFERENCE)
    return candidates.filterTo(mutableSetOf()) {
        it !in listed && it != observedBudgetId && it != chosen && mayShowBudget(it)
    }
}

/** Planning is sealed under each budget's own keys; the new budget takes the old ones when it has none. */
private suspend fun TandemMobileSession.carryPlanning(
    from: String,
    to: String,
) {
    val database = mainStorage?.database ?: return
    val oldKey = planning.keyring.existingKey(from) ?: return
    // Nothing left to move, so a kept copy's changes aren't counted again.
    val dao = database.planningRecordDao()
    if (dao.allMessages(from).isEmpty() && dao.allHistory(from).isEmpty()) return
    planning.keyring.carry(from, to)
    // A receipt of a change the new budget never got would be tidied away there.
    val photos = !mayHoldChanges(from)
    database.movePlanning(from, PlanningCipher(oldKey), to, planning.keyring.cipherFor(to), photos)
}

private suspend fun TandemMobileSession.settle(
    copy: EarlierBudgetCopy,
    name: String,
) {
    val id = copy.budgetId
    if (preferencesStore?.read()?.containsKey(KEPT_PREFIX + id) == true || holdsSomething(id)) return
    if (!copy.nowEncrypted) {
        dropEarlierCopy(id, delete = false)
    } else if (earlierCopies.question == null) {
        earlierCopies.question = EarlierCopyQuestion(id, name)
    }
}

/** Whether anything of [budgetId] here is nowhere else; true when that can't be checked. */
private suspend fun TandemMobileSession.holdsSomething(budgetId: String): Boolean =
    mayHoldChanges(budgetId) ||
        recoverExpected({ listOfNotNull(mainStorage, budgetStorage).any { it.repository.stillNeedsBudget(budgetId) } }) { true }

private suspend fun TandemMobileSession.mayHoldChanges(budgetId: String): Boolean {
    if (budgetId in earlierCopies.holding) return true
    val holds =
        recoverExpected({
            // Unsent changes can wait in the queue alone, so it must be readable.
            !budgetQueue.restoreBudgetReorderQueue() ||
                budgetQueue.pendingBudgetMutationsFor(budgetId).isNotEmpty() ||
                listOfNotNull(mainStorage, budgetStorage).any { budgetId in it.repository.budgetsWithUnresolvedWrites() } ||
                budgetId in vaultsWithUnsentEdits() ||
                copyOnlyChanges(budgetId, password = null)?.count != 0 ||
                apiClient.setAsideCopyMayHoldChanges(budgetId)
        }) { true }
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

internal suspend fun TandemMobileSession.answerEarlierCopy(
    question: EarlierCopyQuestion,
    remove: Boolean,
) {
    earlierCopies.question = null
    val id = question.budgetId
    if (remove) removeKeptCopy(id) else preferencesStore?.putValue(KEPT_PREFIX + id, question.name)
}

private suspend fun TandemMobileSession.removeKeptCopy(budgetId: String) {
    // Checked again: something may have been written since the question was asked.
    earlierCopies.holding -= budgetId
    if (budgetId != observedBudgetId && mayShowBudget(budgetId) && !holdsSomething(budgetId)) {
        expectedResult { dropEarlierCopy(budgetId, delete = true) }
    }
}

/** The old copies the person chose to keep, to remove later from the budget lists. */
internal suspend fun TandemMobileSession.keptEarlierCopies(): List<EarlierCopyQuestion> =
    preferencesStore
        ?.read()
        .orEmpty()
        .filterKeys { it.startsWith(KEPT_PREFIX) }
        .map { (key, name) -> EarlierCopyQuestion(key.removePrefix(KEPT_PREFIX), name) }
        .filter { mayShowBudget(it.budgetId) }

/** Drops the notes about [budgetId] once its copy is gone from this device. */
internal suspend fun TandemMobileSession.forgetEarlierCopy(budgetId: String) {
    preferencesStore?.remove(KEPT_PREFIX + budgetId)
    preferencesStore?.remove(FILE_PREFIX + budgetId)
}
