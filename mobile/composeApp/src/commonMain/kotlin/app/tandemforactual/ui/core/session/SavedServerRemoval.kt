package app.tandemforactual.ui.core.session

import app.tandemforactual.data.store.forgetBudgetServers
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_remove_server_blocked
import app.tandemforactual.ui.generated.resources.session_saved_servers_save_failed
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Forgets saved [server], then erases its budgets here, [vault] copies too. Refused while one has unsent edits. */
internal suspend fun TandemMobileSession.removeSavedServer(
    server: SavedServer,
    vault: EncryptedBudgetVault?,
): Boolean =
    sessionScope
        .async {
            serverSwitchMutex.withLock { withContext(NonCancellable) { removeUnderLock(server, vault) } }
        }.await()

/** The budgets on this device that came from [server] under its saved sign-in. */
internal suspend fun TandemMobileSession.budgetsOf(server: SavedServer): Set<String> =
    budgetServerMap().filterValues { it == server.owner }.keys

private suspend fun TandemMobileSession.removeUnderLock(
    server: SavedServer,
    vault: EncryptedBudgetVault?,
): Boolean {
    rereadSavedServersIfNeeded()
    val target = savedServers.firstOrNull { sameServer(it.serverUrl, server.serverUrl) }
    val budgetIds = target?.let { budgetsOf(it) }.orEmpty()
    val unsentVaults = vaultsWithUnsentEdits()
    val unsentCopies = changedCopies(budgetIds).waiting
    val refusal =
        when {
            target == null -> null

            budgetIds.any { unsentChangeCount(it) > 0 || it in unsentVaults + unsentCopies } -> Res.string.session_remove_server_blocked

            !saveSavedServers(
                savedServers.filterNot { sameServer(it.serverUrl, target.serverUrl) },
            ) -> Res.string.session_saved_servers_save_failed

            else -> null
        }
    if (refusal == null) {
        budgetIds.forEach { eraseBudgetFromDevice(it, vault) }
        preferencesStore?.forgetBudgetServers(budgetIds)
        budgetCatalogVersion += 1
    }
    serverSwitchError = refusal?.let { uiText(it) }
    return refusal == null
}
