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

/**
 * Signs this device out of saved [server] and erases its budgets here, encrypted ones from [vault] too. Its sign-in goes
 * first, so a restart part way leaves budgets no saved server holds, which the next sign-in erases. Refused while one of
 * its budgets has edits it doesn't have yet. False with [TandemMobileSession.serverSwitchError] set when refused.
 */
internal suspend fun TandemMobileSession.removeSavedServer(
    server: SavedServer,
    vault: EncryptedBudgetVault?,
): Boolean =
    sessionScope
        .async {
            serverSwitchMutex.withLock { withContext(NonCancellable) { removeUnderLock(server, vault) } }
        }.await()

private suspend fun TandemMobileSession.removeUnderLock(
    server: SavedServer,
    vault: EncryptedBudgetVault?,
): Boolean {
    val target = savedServers.firstOrNull { sameServer(it.serverUrl, server.serverUrl) }
    val budgetIds = target?.let { saved -> budgetServerMap().filterValues { it == saved.owner }.keys }.orEmpty()
    val unsentVaults = vaultsWithUnsentEdits()
    val refusal =
        when {
            target == null -> null

            budgetIds.any { unsentChangeCount(it) > 0 || it in unsentVaults } -> Res.string.session_remove_server_blocked

            !saveSavedServers(
                savedServers.filterNot { sameServer(it.serverUrl, target.serverUrl) },
            ) -> Res.string.session_saved_servers_save_failed

            else -> null
        }
    if (refusal == null) {
        budgetIds.forEach { eraseBudgetFromDevice(it, vault) }
        preferencesStore?.forgetBudgetServers(budgetIds)
    }
    serverSwitchError = refusal?.let { uiText(it) }
    return refusal == null
}
