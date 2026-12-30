package app.tandemforactual.ui.core.session

import app.tandemforactual.data.store.AppPreferencesStore
import app.tandemforactual.data.store.budgetServers
import app.tandemforactual.data.store.budgetsOfOtherPeople
import app.tandemforactual.data.store.claimBudgets
import app.tandemforactual.data.store.localBudgetIds
import app.tandemforactual.data.store.ownedByAnotherServer
import app.tandemforactual.ui.core.CACHED_BUDGET_CATALOG_KEY
import app.tandemforactual.ui.core.state.decodeCachedBudgetCatalog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Every budget with data on this device, encrypted ones included. */
internal suspend fun TandemMobileSession.localBudgetIdsOnDevice(): Set<String> =
    listOfNotNull(mainStorage?.repository, budgetStorage?.repository).flatMapTo(mutableSetOf()) { it.localBudgetIds() } +
        vaultsWithUnsentEdits() +
        setOfNotNull(boundEncryptedBudgetId) +
        budgetQueue.budgetReorderQueue.moves.map { it.budgetId }

/** Encrypted budgets with a copy in the vault, open or locked, found by the names this device remembers. */
internal suspend fun TandemMobileSession.encryptedCopiesOnDevice(): Set<String> {
    val vault = budgetVault ?: return emptySet()
    val remembered = decodeCachedBudgetCatalog(preferencesStore?.read()?.get(CACHED_BUDGET_CATALOG_KEY).orEmpty())
    val encrypted = (remembered + cachedBudgets + budgets).filter { it.isEncrypted }.mapTo(mutableSetOf()) { it.budgetId }
    return withContext(Dispatchers.Default) { encrypted.filterTo(mutableSetOf()) { vault.hasStore(it) } }
}

/** Budgets whose last known name is kept once the server stops listing them; a locked vault may hold only plans. */
internal suspend fun TandemMobileSession.budgetIdsKeepingNames(): Set<String> = localBudgetIdsOnDevice() + encryptedCopiesOnDevice()

/** Ties every budget on this device that has no server yet to [owner], so another server never takes it over. */
internal suspend fun TandemMobileSession.claimLocalBudgets(owner: String) {
    preferencesStore?.claimBudgets(owner, localBudgetIdsOnDevice() + encryptedCopiesOnDevice())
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
