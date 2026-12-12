package app.tandemforactual.ui.core.session.planning

import app.tandemforactual.data.planning.PlanningCipher
import app.tandemforactual.data.planning.PlanningKeys
import app.tandemforactual.data.planning.PlanningSync
import app.tandemforactual.data.planning.PlanningTransport
import app.tandemforactual.ui.core.session.PlanningKeyring

/** What became of replacing the planning key after losing a device. */
internal enum class PlanningKeyReplacement {
    REPLACED,
    READ_ONLY,
    FOLLOWS_ACTUAL_KEY,
    SYNC_OFF,
    START_OVER_UNFINISHED,
    NOT_CURRENT_KEY,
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
    if (keyring.pendingStartOver(budgetId) != null) return PlanningKeyReplacement.START_OVER_UNFINISHED
    val local = keyring.key(budgetId)
    val shared = transport.key()
    if (shared != null && shared.keyId != PlanningKeys.keyId(local)) return PlanningKeyReplacement.NOT_CURRENT_KEY
    val oldRecovery = keyring.recoveryKey(budgetId)
    val newRecovery = PlanningCipher.newKey()
    keyring.setPreviousRecoveryKey(budgetId, oldRecovery)
    keyring.setRecoveryKey(budgetId, newRecovery)
    val done = sync.rotate(local, PlanningCipher.newKey(), newRecovery) { keyring.replaceKey(budgetId, it) }
    if (!done) keyring.setRecoveryKey(budgetId, oldRecovery)
    keyring.setPreviousRecoveryKey(budgetId, null)
    return if (done) PlanningKeyReplacement.REPLACED else PlanningKeyReplacement.KEY_CHANGED
}
