package app.tandemforactual.ui.core.session.planning

import app.tandemforactual.api.client.ExtensionSyncException
import app.tandemforactual.api.client.ServerBudgetEncryption
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.api.client.budgetSecret
import app.tandemforactual.api.client.serverEncryption
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.planning.PlanningCipher
import app.tandemforactual.data.planning.PlanningKeyMismatchException
import app.tandemforactual.data.planning.PlanningKeyWrapping
import app.tandemforactual.data.planning.PlanningKeys
import app.tandemforactual.data.planning.PlanningSync
import app.tandemforactual.data.store.AppPreferencesStore
import app.tandemforactual.ui.core.session.PlanningKeyring
import app.tandemforactual.ui.core.session.expectedResult
import app.tandemforactual.ui.core.session.recoverExpected
import app.tandemforactual.ui.core.state.PlanningSyncStatus

/**
 * Settles a start over cut short, agrees on the budget's shared planning key, adopts it when another device set it, keeps
 * it wrapped the way Actual's server encrypts the budget now, then exchanges messages. The app and background sync both
 * come through here.
 */
internal suspend fun exchangePlanning(
    apiClient: TandemApiClient,
    keyring: PlanningKeyring,
    sync: PlanningSync,
    budgetId: String,
) {
    exchangePlanning(keyring, sync, budgetId, apiClient.budgetSecret(budgetId)) {
        expectedResult { apiClient.serverEncryption(budgetId) }.getOrNull()
    }
}

/**
 * [exchangePlanning] with the budget's Actual key, if it's open and encrypted, and how Actual's server encrypts the
 * budget now, or null when it can't say. Only the server's answer moves the shared key, never this device's copy of the
 * budget, which can be behind another device's change.
 */
internal suspend fun exchangePlanning(
    keyring: PlanningKeyring,
    sync: PlanningSync,
    budgetId: String,
    budgetSecret: ByteArray?,
    serverEncryption: suspend () -> ServerBudgetEncryption?,
) {
    settleStartOver(keyring, sync, budgetId)
    val local = keyring.key(budgetId)
    val server = ServerAnswer(serverEncryption)
    val shared = agreeOnKey(keyring, sync, budgetId, local, budgetSecret, server)
    if (!shared.contentEquals(local)) sync.switchKey(local, shared) { keyring.replaceKey(budgetId, it) }
    keepSharedKeyWrapped(keyring, sync, budgetId, shared, budgetSecret, server)
    sync.sync(PlanningCipher(shared)).refused?.let { throw it }
}

/** The server's answer, asked for at most once in an exchange and only when it matters. */
private class ServerAnswer(
    private val ask: suspend () -> ServerBudgetEncryption?,
) {
    private var asked = false
    private var answer: ServerBudgetEncryption? = null

    suspend fun get(): ServerBudgetEncryption? {
        if (!asked) {
            answer = ask()
            asked = true
        }
        return answer
    }
}

/**
 * The shared key is under an older budget key, though this device has the budget open with the current one. A device
 * holding the planning key moves it on its next sync; with none left, starting over is the way out.
 */
internal class OlderBudgetKeyException(
    keyId: String,
) : PlanningKeyMismatchException(keyId, PlanningKeyWrapping.BUDGET_KEY)

/**
 * Agrees on the shared key, falling back to the recovery key kept from before an unfinished key replacement or start
 * over. The fallback goes only once the current key is seen to unwrap the shared key, and only if neither key changed
 * since; a shared key not there yet, as in a folder still syncing, doesn't count. An encrypted budget whose shared key is
 * still wrapped under a recovery key takes the one this device has, or the one derived from its planning key. A device
 * that already holds the shared key keeps it while the server says the wrap is about to move to a secret it has.
 */
private suspend fun agreeOnKey(
    keyring: PlanningKeyring,
    sync: PlanningSync,
    budgetId: String,
    local: ByteArray,
    budgetSecret: ByteArray?,
    server: ServerAnswer,
): ByteArray {
    val secret = budgetSecret ?: keyring.recoveryKey(budgetId)
    val wrapping = if (budgetSecret != null) PlanningKeyWrapping.BUDGET_KEY else PlanningKeyWrapping.RECOVERY_KEY
    val fallback = keyring.previousRecoveryKey(budgetId).takeIf { budgetSecret == null }
    val opened = fallback != null && sync.opensSharedKey(secret) == true
    return try {
        sync.agreeOnKey(local, secret, wrapping).also {
            val unchanged =
                keyring.previousRecoveryKey(budgetId).contentEquals(fallback) && keyring.recoveryKey(budgetId).contentEquals(secret)
            if (opened && unchanged) keyring.setPreviousRecoveryKey(budgetId, null)
        }
    } catch (mismatch: PlanningKeyMismatchException) {
        agreeAfterMismatch(keyring, sync, budgetId, local, budgetSecret, server) ?: throw reported(mismatch, server)
    }
}

private suspend fun agreeAfterMismatch(
    keyring: PlanningKeyring,
    sync: PlanningSync,
    budgetId: String,
    local: ByteArray,
    budgetSecret: ByteArray?,
    server: ServerAnswer,
): ByteArray? {
    if (budgetSecret != null) {
        return agreeOnRecoveryKey(sync, local, keyring.recoveryKey(budgetId))
            ?: agreeOnRecoveryKey(sync, local, PlanningKeys.recoveryKeyFor(local, budgetId))
            ?: local.takeIf { sync.holdsAgreedKey(it) && server.get() == ServerBudgetEncryption.THIS_KEY }
    }
    val previous =
        keyring.previousRecoveryKey(budgetId)
            ?: return local.takeIf { sync.holdsAgreedKey(it) && server.get() == ServerBudgetEncryption.OFF }
    return sync.agreeOnKey(local, previous, PlanningKeyWrapping.RECOVERY_KEY).also {
        keyring.setRecoveryKey(budgetId, previous)
        keyring.setPreviousRecoveryKey(budgetId, null)
    }
}

private suspend fun agreeOnRecoveryKey(
    sync: PlanningSync,
    local: ByteArray,
    recoveryKey: ByteArray,
): ByteArray? =
    try {
        sync.agreeOnKey(local, recoveryKey, PlanningKeyWrapping.RECOVERY_KEY)
    } catch (_: PlanningKeyMismatchException) {
        null
    }

/**
 * What a key this device can't open means. One under a budget key asks for the budget's current password, unless Actual
 * no longer encrypts the budget, when the recovery key it moves under next is what helps, or this device already has the
 * budget open with the server's key, when a device holding the planning key can move it, or this device can start over.
 */
private suspend fun reported(
    mismatch: PlanningKeyMismatchException,
    server: ServerAnswer,
): Exception {
    if (mismatch.wrapping != PlanningKeyWrapping.BUDGET_KEY) return mismatch
    return when (server.get()) {
        ServerBudgetEncryption.OFF -> PlanningKeyMismatchException(mismatch.keyId, null)
        ServerBudgetEncryption.THIS_KEY -> OlderBudgetKeyException(mismatch.keyId)
        else -> mismatch
    }
}

/**
 * Keeps the shared key wrapped the way Actual's server encrypts the budget now: under the Actual key this device has open
 * while the server encrypts with it, and under a recovery key once it doesn't encrypt at all. That recovery key is the
 * one every device holding the planning key derives, so devices doing this at once agree, and like any new recovery key
 * Tandem asks to save it. Nothing moves while the server can't say, while it uses a key this device doesn't have, or,
 * for a recovery key, while a key replacement or start over is unfinished.
 */
private suspend fun keepSharedKeyWrapped(
    keyring: PlanningKeyring,
    sync: PlanningSync,
    budgetId: String,
    planningKey: ByteArray,
    budgetSecret: ByteArray?,
    server: ServerAnswer,
) {
    if (sync.opensAgreedKey(budgetSecret ?: keyring.recoveryKey(budgetId))) return
    when (server.get()) {
        ServerBudgetEncryption.THIS_KEY -> {
            budgetSecret?.let { sync.rewrapSharedKey(planningKey, it, PlanningKeyWrapping.BUDGET_KEY) }
        }

        ServerBudgetEncryption.OFF -> {
            if (keyring.previousRecoveryKey(budgetId) != null || keyring.startOverMark(budgetId) != null) return
            val recovery = PlanningKeys.recoveryKeyFor(planningKey, budgetId)
            if (sync.rewrapSharedKey(planningKey, recovery, PlanningKeyWrapping.RECOVERY_KEY)) keyring.setRecoveryKey(budgetId, recovery)
        }

        else -> {
            return
        }
    }
}

/** What one planning sync attempt means for the person: synced, off, or why it has to wait. */
internal suspend fun planningSyncOutcome(attempt: suspend () -> Boolean): PlanningSyncStatus =
    recoverExpected({ if (attempt()) PlanningSyncStatus.SYNCED else PlanningSyncStatus.OFF }) { error ->
        when (error) {
            is OlderBudgetKeyException -> PlanningSyncStatus.NEEDS_KEY_MOVE
            is PlanningKeyMismatchException -> keyMismatchStatus(error)
            is ExtensionSyncException -> extensionFailureStatus(error.status, error.code)
            else -> folderFailureStatus(error) ?: PlanningSyncStatus.WAITING
        }
    }

private fun keyMismatchStatus(mismatch: PlanningKeyMismatchException): PlanningSyncStatus =
    if (mismatch.wrapping ==
        PlanningKeyWrapping.BUDGET_KEY
    ) {
        PlanningSyncStatus.NEEDS_BUDGET_PASSWORD
    } else {
        PlanningSyncStatus.NEEDS_RECOVERY_KEY
    }

/** The last planning sync result for a budget, kept so Sync Center shows what background sync ran into. */
internal object LastPlanningSync {
    private fun key(budgetId: String) = "internal:planning-sync-status:$budgetId"

    private fun doneKey(budgetId: String) = "internal:planning-sync-done:$budgetId"

    suspend fun save(
        database: TandemDatabase,
        budgetId: String,
        status: PlanningSyncStatus,
        /** False when an attempt ended as off without this device having chosen that. */
        offByChoice: Boolean = true,
    ) {
        expectedResult {
            val preferences = AppPreferencesStore(database)
            preferences.putValue(key(budgetId), status.name)
            val done = status == PlanningSyncStatus.SYNCED || (status == PlanningSyncStatus.OFF && offByChoice)
            if (done) preferences.putValue(doneKey(budgetId), "true")
        }
    }

    /** Whether a sync has ever brought this device what others saved, or had nothing to bring. */
    suspend fun done(
        database: TandemDatabase,
        budgetId: String,
    ): Boolean = expectedResult { AppPreferencesStore(database).read()[doneKey(budgetId)] }.getOrNull() != null

    /** A saved problem the person has to fix; a sync that ran or is only waiting isn't one. */
    suspend fun problem(
        database: TandemDatabase,
        budgetId: String,
    ): PlanningSyncStatus? {
        val saved = expectedResult { AppPreferencesStore(database).read()[key(budgetId)] }.getOrNull()
        return PlanningSyncStatus.entries.firstOrNull { it.name == saved }?.takeIf {
            it != PlanningSyncStatus.SYNCED && it != PlanningSyncStatus.OFF && it != PlanningSyncStatus.WAITING
        }
    }
}
