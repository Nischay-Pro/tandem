package app.tandemforactual.ui.core.session

import app.tandemforactual.data.planning.UnsyncedPlanningRecord
import app.tandemforactual.data.store.AppPreferencesStore
import app.tandemforactual.data.store.SignInKind
import app.tandemforactual.data.store.budgetServers
import app.tandemforactual.data.store.ownerKind
import app.tandemforactual.data.store.ownerPerson
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * What signing in to [serverUrl] would delete for good: [plans] kept only on this device, and [lockedBudgetIds], encrypted
 * copies that can't be checked for any, and [setAsideBudgetIds], old copies nothing can open. [hiddenBudgetIds] may not be
 * this person's, so nothing else is said about them.
 */
internal class PlansAtRisk(
    val serverUrl: String,
    val plans: List<UnsyncedPlanningRecord>,
    val lockedBudgetIds: Set<String>,
    val setAsideBudgetIds: Set<String>,
    val hiddenBudgetIds: Set<String>,
) {
    val budgetIds: Set<String>
        get() = plans.mapTo(mutableSetOf()) { it.budgetId } + lockedBudgetIds + setAsideBudgetIds + hiddenBudgetIds

    /** Whether a backup could keep any of it; nothing can back up an old copy. */
    val canBeKept: Boolean get() = plans.isNotEmpty() || lockedBudgetIds.isNotEmpty() || hiddenBudgetIds.isNotEmpty()
}

/** [session] is the new sign-in, kept in memory only until the person answers. */
internal class SignInQuestion(
    val atRisk: PlansAtRisk,
    val session: String,
)

internal class SwitchQuestion(
    val atRisk: PlansAtRisk,
    val server: SavedServer,
)

/** The plans that erasing [erase] for [owner] would lose, or null when there are none beyond those [approved]. */
internal suspend fun TandemMobileSession.plansAtRisk(
    store: AppPreferencesStore,
    erase: Set<String>,
    owner: String,
    serverUrl: String,
    approved: Set<String>,
): PlansAtRisk? {
    if (erase.isEmpty()) return null
    val plans = unsyncedPlanningRecords().filter { it.budgetId in erase }
    val locked = lockedCopies(erase)
    val setAside = setAsideCopies(erase)
    val atRisk = plans.mapTo(mutableSetOf()) { it.budgetId } + locked + setAside
    if (approved.containsAll(atRisk)) return null
    val preferences = store.read()
    val active = preferences[AppPreferencesStore.ACTIVE_SERVER_KEY].orEmpty()
    val servers = budgetServers(preferences)
    val shown = atRisk.filterTo(mutableSetOf()) { (servers[it] ?: active) == active && isSamePerson(active, owner) }
    return PlansAtRisk(serverUrl, plans.filter { it.budgetId in shown }, locked intersect shown, setAside intersect shown, atRisk - shown)
}

/** The encrypted copies among [budgetIds] whose plans can't be read, because they're locked. */
private suspend fun TandemMobileSession.lockedCopies(budgetIds: Set<String>): Set<String> =
    withContext(Dispatchers.Default) {
        budgetIds.filterTo(mutableSetOf()) { it != boundEncryptedBudgetId && budgetVault?.hasStore(it) == true }
    }

private suspend fun TandemMobileSession.setAsideCopies(budgetIds: Set<String>): Set<String> =
    withContext(Dispatchers.Default) { budgetIds intersect budgetVault?.setAsideBudgetIds.orEmpty() }

/**
 * Whether deleting some budgets loses [plans] kept only on this device, [locked] copies that can't be checked for any, or
 * old copies that were [setAside].
 */
internal class PlanLoss(
    val plans: Boolean,
    val locked: Boolean,
    val setAside: Boolean = false,
)

/** Plans and locked copies when this device's data can't be read, so the person is warned either way. */
private suspend fun TandemMobileSession.planLossOr(budgetIds: suspend () -> Set<String>): PlanLoss =
    recoverExpected({
        val ids = budgetIds()
        PlanLoss(
            plans = unsyncedPlanningRecords().any { it.budgetId in ids },
            locked = lockedCopies(ids).isNotEmpty(),
            setAside = setAsideCopies(ids).isNotEmpty(),
        )
    }) { PlanLoss(plans = true, locked = true) }

internal suspend fun TandemMobileSession.planLossFor(budgetId: String): PlanLoss = planLossOr { setOf(budgetId) }

internal suspend fun TandemMobileSession.planLossFor(server: SavedServer): PlanLoss = planLossOr { budgetsOf(server) }

/** What deleting every budget known here would lose, the open one included. */
internal suspend fun TandemMobileSession.planLossForAll(openBudgetId: String): PlanLoss =
    planLossOr {
        localBudgetIdsOnDevice() + budgetServerMap().keys + openBudgetId +
            (budgets + cachedBudgets + heldBudgets.map { it.budget } + savedServers.flatMap { it.budgets }).map { it.budgetId }
    }

/** Whether both sign-ins are a server's only one, or name the same person; an API key never says whose it is. */
private fun isSamePerson(
    first: String,
    second: String,
): Boolean =
    first.isNotEmpty() &&
        listOf(first, second).none { ownerKind(it) == SignInKind.API_KEY } &&
        ownerPerson(first) == ownerPerson(second)

/** Drops the waiting sign-in; whoever was signed in before still is, with every budget and plan as it was. */
internal suspend fun TandemMobileSession.declineSignIn() {
    signInQuestion = null
    expectedResult { loadCachedBudgets() }
}
