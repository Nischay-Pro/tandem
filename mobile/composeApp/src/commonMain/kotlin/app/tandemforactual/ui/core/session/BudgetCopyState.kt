package app.tandemforactual.ui.core.session

import app.tandemforactual.api.client.BudgetCatalogItem
import app.tandemforactual.api.client.DeviceCopyChanges
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.budgetsWithUnresolvedWrites
import app.tandemforactual.data.store.countWrites
import app.tandemforactual.data.store.findCachedBudgetIds
import app.tandemforactual.data.store.findWrite
import app.tandemforactual.data.store.observePendingWrites
import app.tandemforactual.data.store.observeSyncState
import app.tandemforactual.data.store.readSyncState
import app.tandemforactual.ui.core.CONFLICT_STATUS
import app.tandemforactual.ui.core.QUEUED_STATUS
import app.tandemforactual.ui.core.REJECTED_STATUS
import app.tandemforactual.ui.core.SENDING_STATUS
import app.tandemforactual.ui.core.UNCERTAIN_STATUS
import app.tandemforactual.ui.core.session.budget.pendingBudgetMutationsFor
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.onStart

/** What this device holds of a budget, for the lists budgets are picked from. */
internal data class BudgetCopyState(
    /** Whether a complete copy is here, so the budget opens offline. */
    val downloaded: Boolean,
    /** The copy is encrypted and not open now, so when it last synced isn't known. */
    val locked: Boolean = false,
    val lastSyncedAtEpochMs: Long? = null,
    val waiting: Int = 0,
    val needsReview: Boolean = false,
    /** Something waits in a locked budget, whose changes can't be counted. */
    val waitingUncounted: Boolean = false,
    /** The signed-in server no longer has the budget, so this copy syncs with nothing. */
    val onlyHere: Boolean = false,
) {
    val hasUnsent: Boolean get() = waiting > 0 || needsReview || waitingUncounted
}

/**
 * The state of each of [budgets] here, by id, again whenever its changes or last sync do. [vault] says which encrypted
 * budgets have a copy without unlocking them.
 */
internal fun TandemMobileSession.observeBudgetCopies(
    budgets: List<BudgetCatalogItem>,
    vault: EncryptedBudgetVault?,
): Flow<Map<String, BudgetCopyState>> {
    val repositories = listOfNotNull(mainStorage, budgetStorage).map { it.repository }
    val changes =
        repositories.flatMap { repository ->
            budgets.flatMap { budget ->
                listOf(
                    repository.observePendingWrites(budget.budgetId).map { },
                    repository.observeSyncState(budget.budgetId).map { },
                )
            }
        }
    return flow {
        var onlyInCopies: Map<String, DeviceCopyChanges?>? = null
        changes.merge().onStart { emit(Unit) }.conflate().collect {
            val unlocked = vaultsWithUnsentEdits()
            val gone = goneFromServer(budgets.mapTo(mutableSetOf()) { it.budgetId })
            val states =
                budgets.associate {
                    it.budgetId to copyState(it, repositories, vault, unlocked).copy(onlyHere = it.budgetId in gone)
                }
            val before = onlyInCopies
            if (before == null) {
                emit(states.filterValues { !it.downloaded || it.locked || it.hasUnsent })
            } else {
                emit(states.countingCopies(before))
            }
            val counted = states.filterValues { it.downloaded && !it.waitingUncounted }.mapValues { (id) -> savedOnlyInCopy(id) }
            onlyInCopies = counted
            emit(states.countingCopies(counted))
        }
    }.distinctUntilChanged()
}

/** The budgets with work this server doesn't have yet that [pendingWorkBlocker] waits for, apart from locked ones. */
internal suspend fun TandemMobileSession.budgetsWithUnsentWork(ignoring: Set<String>): Set<String> {
    val waiting =
        budgetQueue.budgetReorderQueue.moves.map { it.budgetId } +
            listOfNotNull(mainStorage, budgetStorage).flatMap { it.repository.budgetsWithUnresolvedWrites() } +
            changedCopies(localBudgetIdsOnDevice() + budgetServerMap().keys - ignoring).waiting +
            budgetsWithSealedEntries(setOfNotNull(boundEncryptedBudgetId))
    return waiting.toSet() - ignoring
}

/** The budget to open so that [pendingWorkBlocker] stops waiting, or null when it waits for something else. */
internal suspend fun TandemMobileSession.budgetHoldingWork(ignoring: Set<String>): String? =
    budgetsWithUnsentWork(ignoring).firstOrNull() ?: (vaultsWithUnsentEdits() - ignoring).firstOrNull()

private suspend fun TandemMobileSession.copyState(
    budget: BudgetCatalogItem,
    repositories: List<LocalBudgetRepository>,
    vault: EncryptedBudgetVault?,
    vaultsWithUnsent: Set<String>,
): BudgetCopyState {
    val id = budget.budgetId
    val complete = repositories.firstOrNull { id in it.findCachedBudgetIds() }
    val locked = budget.isEncrypted && boundEncryptedBudgetId != id
    val stores = repositories.distinct()
    val counted = stores.sumOf { it.countWrites(id, QUEUED_STATUS) + it.countWrites(id, SENDING_STATUS) }
    val uncounted =
        budgetQueue.pendingBudgetMutationsFor(id).map { it.operationId }.distinct().count { operationId ->
            stores.none { it.findWrite(operationId)?.status in setOf(QUEUED_STATUS, SENDING_STATUS) }
        }
    val waiting = counted + uncounted
    val undecided = stores.any { store -> listOf(UNCERTAIN_STATUS, CONFLICT_STATUS, REJECTED_STATUS).any { store.countWrites(id, it) > 0 } }
    val lockedUnsent = locked && id in vaultsWithUnsent
    val stored = budget.isEncrypted && vault.holdsCopyOf(id)
    return BudgetCopyState(
        downloaded = complete != null || stored,
        locked = locked && complete == null && stored,
        lastSyncedAtEpochMs = complete?.readSyncState(id)?.lastSyncedAtEpochMs,
        waiting = waiting,
        needsReview = undecided || (id in replacedBudgets && (waiting > 0 || lockedUnsent)),
        waitingUncounted = lockedUnsent,
    )
}

/** Changes the copy of [budgetId] applied that Actual may not have, though no edit waits for them any more. */
private suspend fun TandemMobileSession.savedOnlyInCopy(budgetId: String): DeviceCopyChanges? {
    val queued = expectedResult { queuedOperations(budgetId) }.getOrNull() ?: return null
    return copyOnlyChanges(budgetId, password = null, queued)
}

private fun Map<String, BudgetCopyState>.countingCopies(onlyInCopies: Map<String, DeviceCopyChanges?>): Map<String, BudgetCopyState> =
    mapValues { (id, state) ->
        val copy = onlyInCopies[id] ?: return@mapValues state
        state.copy(waiting = unsentTotal(state.waiting, copy.notApplied.size.coerceAtMost(state.waiting), copy.count))
    }
