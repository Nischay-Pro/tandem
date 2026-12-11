package app.tandemforactual.ui.core.session.planning

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.tandemforactual.data.planning.PlanningCipher
import app.tandemforactual.data.planning.PlanningKeys
import app.tandemforactual.data.planning.PlanningResetUnsupportedException
import app.tandemforactual.data.planning.PlanningSync
import app.tandemforactual.ui.core.session.PlanningKeyring

internal enum class PlanningStartOver {
    DONE,
    CHANGED_ELSEWHERE,
    NEEDS_SERVER,
    UPDATE_SERVER,
    FAILED,
}

/** What this device learned about each budget's shared planning key from its own planning syncs. */
internal class PlanningKeyStatus {
    private val stuck = mutableStateMapOf<String, String>()
    private val refused = mutableStateMapOf<String, String>()

    /** The budget whose planning details last synced here. */
    var lastSynced by mutableStateOf<String?>(null)
        private set

    /** Counts this device's successful planning syncs, so a prompt can look again after each one. */
    var syncs by mutableIntStateOf(0)
        private set

    /** The id of the shared key this device couldn't unwrap for [budgetId], or null when it isn't stuck. */
    fun stuckOn(budgetId: String): String? = stuck[budgetId]

    /** Stuck on a key that no other device is known to have started over with already. */
    fun canStartOver(budgetId: String): Boolean = stuck[budgetId]?.let { it != refused[budgetId] } == true

    fun couldNotUnwrap(
        budgetId: String,
        keyId: String,
    ) {
        stuck[budgetId] = keyId
    }

    /** Another device already started over with the key this device is now stuck on; only a newer key offers it again. */
    fun startedOverElsewhere(budgetId: String) {
        stuck[budgetId]?.let { refused[budgetId] = it }
    }

    fun synced(budgetId: String) {
        stuck.remove(budgetId)
        refused.remove(budgetId)
        lastSynced = budgetId
        syncs++
    }
}

/**
 * Keeps the new recovery key, with the old one as the fallback a key replacement uses and the new key's id as pending,
 * before the server is asked. Only a definite refusal puts the old one back; after a failure whose outcome is unknown,
 * [settleStartOver] decides on the next contact.
 */
internal suspend fun replaceKeysToStartOver(
    keyring: PlanningKeyring,
    sync: PlanningSync,
    budgetId: String,
    stuckOn: String,
): PlanningStartOver {
    val oldRecovery = keyring.recoveryKey(budgetId)
    val oldPrevious = keyring.previousRecoveryKey(budgetId)
    val newRecovery = PlanningCipher.newKey()
    val newKey = PlanningCipher.newKey()
    keyring.setPreviousRecoveryKey(budgetId, oldRecovery)
    keyring.setRecoveryKey(budgetId, newRecovery)
    keyring.setPendingStartOver(budgetId, PlanningKeys.keyId(newKey))
    val restore = {
        keyring.setRecoveryKey(budgetId, oldRecovery)
        keyring.setPreviousRecoveryKey(budgetId, oldPrevious)
        keyring.setPendingStartOver(budgetId, null)
    }
    val secrets = listOfNotNull(oldRecovery, oldPrevious)
    val done =
        try {
            sync.startOver(keyring.key(budgetId), newKey, newRecovery, stuckOn, secrets) { keyring.replaceKey(budgetId, it) }
        } catch (unsupported: PlanningResetUnsupportedException) {
            restore()
            throw unsupported
        }
    if (!done) {
        restore()
        return PlanningStartOver.CHANGED_ELSEWHERE
    }
    keyring.setPreviousRecoveryKey(budgetId, null)
    keyring.setPendingStartOver(budgetId, null)
    return PlanningStartOver.DONE
}

/**
 * After a start over whose outcome this device never heard: when the server holds the key it asked for, the new
 * recovery key stays and still needs saving; otherwise the previous one comes back.
 */
internal suspend fun settleStartOver(
    keyring: PlanningKeyring,
    sync: PlanningSync,
    budgetId: String,
) {
    val pending = keyring.pendingStartOver(budgetId) ?: return
    if (!sync.settleStartOver(pending)) keyring.previousRecoveryKey(budgetId)?.let { keyring.setRecoveryKey(budgetId, it) }
    keyring.setPreviousRecoveryKey(budgetId, null)
    keyring.setPendingStartOver(budgetId, null)
}
