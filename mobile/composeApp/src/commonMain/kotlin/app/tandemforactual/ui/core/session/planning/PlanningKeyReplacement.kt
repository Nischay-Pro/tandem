package app.tandemforactual.ui.core.session.planning

import app.tandemforactual.data.planning.PlanningCipher
import app.tandemforactual.data.planning.PlanningKeys
import app.tandemforactual.data.planning.PlanningSync
import app.tandemforactual.data.planning.PlanningTransport
import app.tandemforactual.ui.core.session.PlanningKeyring
import app.tandemforactual.ui.core.state.PlanningSyncStatus

/** What became of replacing the planning key after losing a device. */
internal enum class PlanningKeyReplacement {
    REPLACED,
    BUDGET_NOT_OPEN,
    READ_ONLY,
    FOLLOWS_ACTUAL_KEY,
    SYNC_OFF,
    FOLDER_PROBLEM,
    START_OVER_UNFINISHED,
    NOT_CURRENT_KEY,
    NOT_SHARED_YET,
    KEY_CHANGED,
    FAILED,
}

/**
 * Whether a budget's planning key follows its Actual key, as while this device has it open with that key, even when the
 * budget list still says it isn't encrypted. Such a key has no recovery key to save or replace.
 */
internal fun planningKeyFollowsActual(
    budgetId: String,
    openWithActualKey: Set<String>,
): Boolean = budgetId in openWithActualKey

/**
 * Moves this device's planning details to a new key and recovery key, once any start over is settled and only while this
 * device holds the current shared key.
 */
internal suspend fun replaceLostDeviceKey(
    keyring: PlanningKeyring,
    sync: PlanningSync,
    transport: PlanningTransport,
    budgetId: String,
): PlanningKeyReplacement {
    settleStartOver(keyring, sync, budgetId)
    return replacementBlocker(keyring, transport, budgetId) ?: rotateKeys(keyring, sync, budgetId)
}

/** Why the key can't be replaced yet, or null when this device holds the current shared key. */
private suspend fun replacementBlocker(
    keyring: PlanningKeyring,
    transport: PlanningTransport,
    budgetId: String,
): PlanningKeyReplacement? {
    if (keyring.pendingStartOver(budgetId) != null) return PlanningKeyReplacement.START_OVER_UNFINISHED
    val local = keyring.key(budgetId)
    val shared = transport.key() ?: return PlanningKeyReplacement.NOT_SHARED_YET
    return PlanningKeyReplacement.NOT_CURRENT_KEY.takeIf { shared.keyId != PlanningKeys.keyId(local) }
}

private suspend fun rotateKeys(
    keyring: PlanningKeyring,
    sync: PlanningSync,
    budgetId: String,
): PlanningKeyReplacement {
    val oldRecovery = keyring.recoveryKey(budgetId)
    val newRecovery = PlanningCipher.newKey()
    keyring.setPreviousRecoveryKey(budgetId, oldRecovery)
    keyring.setRecoveryKey(budgetId, newRecovery)
    val done = sync.rotate(keyring.key(budgetId), PlanningCipher.newKey(), newRecovery) { keyring.replaceKey(budgetId, it) }
    if (!done) keyring.setRecoveryKey(budgetId, oldRecovery)
    keyring.setPreviousRecoveryKey(budgetId, null)
    return if (done) PlanningKeyReplacement.REPLACED else PlanningKeyReplacement.KEY_CHANGED
}

/** A failed replacement: a planning sync folder to pick or set up again, or anything else, which a later try can fix. */
internal fun replacementFailure(error: Exception): PlanningKeyReplacement =
    when (folderFailureStatus(error)) {
        null, PlanningSyncStatus.WAITING -> PlanningKeyReplacement.FAILED
        else -> PlanningKeyReplacement.FOLDER_PROBLEM
    }
