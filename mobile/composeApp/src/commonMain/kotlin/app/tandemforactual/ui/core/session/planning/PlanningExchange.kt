package app.tandemforactual.ui.core.session.planning

import app.tandemforactual.api.client.ExtensionSyncException
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.planning.PlanningCipher
import app.tandemforactual.data.planning.PlanningKeyMismatchException
import app.tandemforactual.data.planning.PlanningKeys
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
 * Settles a start over cut short, agrees on the budget's shared planning key, adopts it when another device set it, keeps
 * it wrapped the way the budget is encrypted now, then exchanges messages. The app and background sync both come through
 * here.
 */
internal suspend fun exchangePlanning(
    apiClient: TandemApiClient,
    keyring: PlanningKeyring,
    sync: PlanningSync,
    budgetId: String,
) {
    exchangePlanning(keyring, sync, budgetId, apiClient.budgetSecret(budgetId)) { apiClient.storedCopyEncrypted(budgetId) == false }
}

/** [exchangePlanning] with the budget's Actual key, if it's open and encrypted, and whether its device copy is unencrypted. */
internal suspend fun exchangePlanning(
    keyring: PlanningKeyring,
    sync: PlanningSync,
    budgetId: String,
    budgetSecret: ByteArray?,
    unencrypted: suspend () -> Boolean,
) {
    settleStartOver(keyring, sync, budgetId)
    val local = keyring.key(budgetId)
    val shared = agreeOnKey(keyring, sync, budgetId, local, budgetSecret, unencrypted)
    if (!shared.contentEquals(local)) sync.switchKey(local, shared) { keyring.replaceKey(budgetId, it) }
    keepSharedKeyWrapped(keyring, sync, budgetId, shared, budgetSecret, unencrypted)
    sync.sync(PlanningCipher(shared))
}

/**
 * Agrees on the shared key, falling back to the recovery key kept from before an unfinished key replacement or start
 * over. The fallback goes only once the current key is seen to unwrap the shared key, and only if neither key changed
 * since; a shared key not there yet, as in a folder still syncing, doesn't count. An encrypted budget whose shared key is
 * still wrapped under a recovery key, as before Actual encrypted it, takes the recovery key this device has. Once Actual
 * stops encrypting the budget, a device that already holds the shared key keeps it while it's still wrapped under the
 * budget's old Actual key.
 */
private suspend fun agreeOnKey(
    keyring: PlanningKeyring,
    sync: PlanningSync,
    budgetId: String,
    local: ByteArray,
    budgetSecret: ByteArray?,
    unencrypted: suspend () -> Boolean,
): ByteArray {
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
        if (budgetSecret != null) return agreeOnRecoveryKey(keyring, sync, budgetId, local) ?: throw mismatch
        val previous = keyring.previousRecoveryKey(budgetId)
        if (previous == null) return local.takeIf { sync.holdsAgreedKey(it) && unencrypted() } ?: throw mismatch
        sync.agreeOnKey(local, previous).also {
            keyring.setRecoveryKey(budgetId, previous)
            keyring.setPreviousRecoveryKey(budgetId, null)
        }
    }
}

private suspend fun agreeOnRecoveryKey(
    keyring: PlanningKeyring,
    sync: PlanningSync,
    budgetId: String,
    local: ByteArray,
): ByteArray? =
    try {
        sync.agreeOnKey(local, keyring.recoveryKey(budgetId))
    } catch (_: PlanningKeyMismatchException) {
        null
    }

/**
 * Keeps the shared key wrapped the way Actual encrypts the budget now: under its Actual key while it's encrypted, and under
 * a recovery key once it isn't. That recovery key is the one every device holding the planning key derives, so devices
 * doing this at once agree, and like any new recovery key Tandem asks to save it. Nothing changes while a key replacement
 * or start over is unfinished, or when the budget's copy isn't known to be unencrypted.
 */
private suspend fun keepSharedKeyWrapped(
    keyring: PlanningKeyring,
    sync: PlanningSync,
    budgetId: String,
    planningKey: ByteArray,
    budgetSecret: ByteArray?,
    unencrypted: suspend () -> Boolean,
) {
    if (budgetSecret != null) {
        if (!sync.opensAgreedKey(budgetSecret)) sync.rewrapSharedKey(planningKey, budgetSecret)
        return
    }
    if (sync.opensAgreedKey(keyring.recoveryKey(budgetId))) return
    if (keyring.previousRecoveryKey(budgetId) != null || keyring.startOverMark(budgetId) != null || !unencrypted()) return
    val recovery = PlanningKeys.recoveryKeyFor(planningKey, budgetId)
    if (sync.rewrapSharedKey(planningKey, recovery)) keyring.setRecoveryKey(budgetId, recovery)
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
