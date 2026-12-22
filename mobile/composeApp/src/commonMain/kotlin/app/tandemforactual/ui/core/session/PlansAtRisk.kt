package app.tandemforactual.ui.core.session

import app.tandemforactual.data.planning.UnsyncedPlanningRecord
import app.tandemforactual.data.planning.deviceOnlyPlanningRecords
import app.tandemforactual.data.store.AppPreferencesStore
import app.tandemforactual.data.store.SignInKind
import app.tandemforactual.data.store.budgetServers
import app.tandemforactual.data.store.ownerKind
import app.tandemforactual.data.store.ownerPerson
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * What signing in to [serverUrl] would delete for good: [plans] kept only on this device, and [lockedBudgetIds], encrypted
 * copies that can't be checked for any. [hiddenBudgetIds] may not be this person's, so nothing else is said about them.
 */
internal class PlansAtRisk(
    val serverUrl: String,
    val plans: List<UnsyncedPlanningRecord>,
    val lockedBudgetIds: Set<String>,
    val hiddenBudgetIds: Set<String>,
) {
    val budgetIds: Set<String> get() = plans.mapTo(mutableSetOf()) { it.budgetId } + lockedBudgetIds + hiddenBudgetIds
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
    val plans =
        listOfNotNull(mainStorage, budgetStorage)
            .flatMap { it.database.planningRecordDao().deviceOnlyPlanningRecords() }
            .filter { it.budgetId in erase }
    val locked = withContext(Dispatchers.Default) { erase.filter { it != boundEncryptedBudgetId && budgetVault?.hasStore(it) == true } }
    val atRisk = plans.mapTo(mutableSetOf()) { it.budgetId } + locked
    if (approved.containsAll(atRisk)) return null
    val preferences = store.read()
    val active = preferences[AppPreferencesStore.ACTIVE_SERVER_KEY].orEmpty()
    val servers = budgetServers(preferences)
    val shown = atRisk.filterTo(mutableSetOf()) { (servers[it] ?: active) == active && isSamePerson(active, owner) }
    return PlansAtRisk(serverUrl, plans.filter { it.budgetId in shown }, locked.filterTo(mutableSetOf()) { it in shown }, atRisk - shown)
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
