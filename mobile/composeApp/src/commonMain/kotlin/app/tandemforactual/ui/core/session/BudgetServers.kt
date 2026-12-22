package app.tandemforactual.ui.core.session

import app.tandemforactual.data.store.AppPreferencesStore
import app.tandemforactual.data.store.budgetServers
import app.tandemforactual.data.store.budgetsOfOtherPeople
import app.tandemforactual.data.store.claimBudgets
import app.tandemforactual.data.store.localBudgetIds
import app.tandemforactual.data.store.ownedByAnotherServer

/** Every budget with data on this device, encrypted ones included. */
internal suspend fun TandemMobileSession.localBudgetIdsOnDevice(): Set<String> =
    listOfNotNull(mainStorage?.repository, budgetStorage?.repository).flatMapTo(mutableSetOf()) { it.localBudgetIds() } +
        vaultsWithUnsentEdits() +
        setOfNotNull(boundEncryptedBudgetId) +
        budgetQueue.budgetReorderQueue.moves.map { it.budgetId }

/** Ties every budget on this device that has no server yet to [owner], so another server never takes it over. */
internal suspend fun TandemMobileSession.claimLocalBudgets(owner: String) {
    preferencesStore?.claimBudgets(owner, localBudgetIdsOnDevice())
}

/** The server each budget on this device came from; budgets with none came from the signed-in one. */
internal suspend fun TandemMobileSession.budgetServerMap(): Map<String, String> = preferencesStore?.read()?.let(::budgetServers).orEmpty()

/** Budgets on this device that came from another server than the signed-in one, so they stay out of its list. */
internal suspend fun TandemMobileSession.budgetsFromOtherServers(): Set<String> {
    val store = preferencesStore ?: return emptySet()
    val preferences = readSettingsPatiently { store.read() }
    return budgetServers(preferences).keys.filterTo(mutableSetOf()) { ownedByAnotherServer(preferences, it) }
}

/** Budgets on this device kept under other sign-ins to the signed-in server. */
internal suspend fun TandemMobileSession.budgetsKeptForOthers(): Set<String> {
    val store = preferencesStore ?: return emptySet()
    return readSettingsPatiently { budgetsOfOtherPeople(store.read()) }.keys
}

/** Whether [budgetId]'s copy here belongs to the current sign-in, so it may be shown. */
internal suspend fun TandemMobileSession.mayShowBudget(budgetId: String): Boolean =
    isCurrentIdentityCacheOwner() &&
        readSettingsOr(false) { preferencesStore?.read()?.let { ownedByAnotherServer(it, budgetId) } != true }

internal suspend fun AppPreferencesStore.activeServer(): String? = read()[AppPreferencesStore.ACTIVE_SERVER_KEY]?.takeIf(String::isNotBlank)
