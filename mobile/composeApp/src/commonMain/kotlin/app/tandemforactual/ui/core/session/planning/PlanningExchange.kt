package app.tandemforactual.ui.core.session.planning

import app.tandemforactual.api.client.ExtensionSyncException
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.planning.PlanningCipher
import app.tandemforactual.data.planning.PlanningKeyMismatchException
import app.tandemforactual.data.planning.PlanningSync
import app.tandemforactual.data.store.AppPreferencesStore
import app.tandemforactual.ui.core.session.PlanningKeyring
import app.tandemforactual.ui.core.session.runCatchingExceptCancellation
import app.tandemforactual.ui.core.state.PlanningSyncStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex

/** One planning exchange at a time in this process, so the app and background sync never interleave. */
internal val planningExchangeLock = Mutex()

/**
 * Settles a start over cut short, agrees on the budget's shared planning key, adopts it when another device set it, then
 * exchanges messages. The app and background sync both come through here.
 */
internal suspend fun exchangePlanning(
    apiClient: TandemApiClient,
    keyring: PlanningKeyring,
    sync: PlanningSync,
    budgetId: String,
) {
    settleStartOver(keyring, sync, budgetId)
    val local = keyring.key(budgetId)
    val shared = agreeOnKey(apiClient, keyring, sync, budgetId, local)
    if (!shared.contentEquals(local)) sync.switchKey(local, shared) { keyring.replaceKey(budgetId, it) }
    sync.sync(PlanningCipher(shared))
}

/**
 * Agrees on the shared key, falling back to the recovery key kept from before an unfinished key replacement or start
 * over. The fallback goes only once the current key is seen to unwrap the shared key, and only if neither key changed
 * since; a shared key not there yet, as in a folder still syncing, doesn't count.
 */
private suspend fun agreeOnKey(
    apiClient: TandemApiClient,
    keyring: PlanningKeyring,
    sync: PlanningSync,
    budgetId: String,
    local: ByteArray,
): ByteArray {
    val budgetSecret = apiClient.budgetSecret(budgetId)
    val secret = budgetSecret ?: keyring.recoveryKey(budgetId)
    val fallback = keyring.previousRecoveryKey(budgetId).takeIf { budgetSecret == null }
    val opened = fallback != null && sync.opensSharedKey(secret) == true
    return try {
        sync.agreeOnKey(local, secret).also {
            val unchanged =
                keyring.previousRecoveryKey(budgetId).contentEquals(fallback) && keyring.recoveryKey(budgetId).contentEquals(secret)
            if (opened && unchanged) keyring.setPreviousRecoveryKey(budgetId, null)
        }
    } catch (mismatch: PlanningKeyMismatchException) {
        val previous = keyring.previousRecoveryKey(budgetId)?.takeIf { budgetSecret == null } ?: throw mismatch
        sync.agreeOnKey(local, previous).also {
            keyring.setRecoveryKey(budgetId, previous)
            keyring.setPreviousRecoveryKey(budgetId, null)
        }
    }
}

/** What one planning sync attempt means for the person: synced, off, or why it has to wait. */
internal suspend fun planningSyncOutcome(attempt: suspend () -> Boolean): PlanningSyncStatus =
    try {
        if (attempt()) PlanningSyncStatus.SYNCED else PlanningSyncStatus.OFF
    } catch (error: CancellationException) {
        throw error
    } catch (_: PlanningKeyMismatchException) {
        PlanningSyncStatus.NEEDS_RECOVERY_KEY
    } catch (error: ExtensionSyncException) {
        extensionFailureStatus(error.status, error.code)
    } catch (error: Exception) {
        folderFailureStatus(error) ?: PlanningSyncStatus.WAITING
    }

/** The last planning sync result for a budget, kept so Sync Center shows what background sync ran into. */
internal object LastPlanningSync {
    private fun key(budgetId: String) = "internal:planning-sync-status:$budgetId"

    suspend fun save(
        database: TandemDatabase,
        budgetId: String,
        status: PlanningSyncStatus,
    ) {
        runCatchingExceptCancellation { AppPreferencesStore(database).putValue(key(budgetId), status.name) }
    }

    /** A saved problem the person has to fix; a sync that ran or is only waiting isn't one. */
    suspend fun problem(
        database: TandemDatabase,
        budgetId: String,
    ): PlanningSyncStatus? {
        val saved = runCatchingExceptCancellation { AppPreferencesStore(database).read()[key(budgetId)] }.getOrNull()
        return PlanningSyncStatus.entries.firstOrNull { it.name == saved }?.takeIf {
            it != PlanningSyncStatus.SYNCED && it != PlanningSyncStatus.OFF && it != PlanningSyncStatus.WAITING
        }
    }
}
