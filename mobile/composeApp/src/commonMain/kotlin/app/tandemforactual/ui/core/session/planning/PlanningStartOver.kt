package app.tandemforactual.ui.core.session.planning

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.tandemforactual.data.planning.PlanningCipher
import app.tandemforactual.data.planning.PlanningKeys
import app.tandemforactual.data.planning.PlanningResetUnsupportedException
import app.tandemforactual.data.planning.PlanningStartOverRefusal
import app.tandemforactual.data.planning.PlanningSync
import app.tandemforactual.ui.core.session.PlanningKeyring
import app.tandemforactual.ui.core.session.StartOverMark

/** What became of a recovery key typed in: used, not the key that opens the shared one, or not checked yet. */
internal enum class RecoveryKeyEntry {
    USED,
    WRONG,
    UNCHECKED,
}

internal enum class PlanningStartOver {
    DONE,
    CHANGED_ELSEWHERE,
    OPENS_HERE,
    NO_SHARED_KEY,
    NEEDS_SERVER,
    UPDATE_SERVER,
    FAILED,
}

/** What this device learned about each budget's shared planning key from its own planning syncs this session. */
internal class PlanningKeyStatus {
    private val stuck = mutableStateMapOf<String, String>()
    private val attempts = mutableStateMapOf<String, Int>()

    /** The budget whose planning details last synced here. */
    var lastSynced by mutableStateOf<String?>(null)
        private set

    /** Counts this device's successful planning syncs, so a prompt can look again after each one. */
    var syncs by mutableIntStateOf(0)
        private set

    /** Counts this device's planning syncs of [budgetId], whatever their result, so state they may settle is read again. */
    fun attempts(budgetId: String): Int = attempts[budgetId] ?: 0

    fun attempted(budgetId: String) {
        attempts[budgetId] = attempts(budgetId) + 1
    }

    /** The id of the shared key this device couldn't unwrap for [budgetId], or null when it isn't stuck. */
    fun stuckOn(budgetId: String): String? = stuck[budgetId]

    /** Stuck on a key that, as far as [keyring] remembers, no other device already started over with. */
    fun canStartOver(
        budgetId: String,
        keyring: PlanningKeyring,
    ): Boolean {
        val keyId = stuck[budgetId] ?: return false
        val mark = keyring.startOverMark(budgetId)
        return !(mark is StartOverMark.Refused && (mark.keyId == null || mark.keyId == keyId))
    }

    fun couldNotUnwrap(
        budgetId: String,
        keyId: String,
    ) {
        stuck[budgetId] = keyId
    }

    fun synced(budgetId: String) {
        stuck.remove(budgetId)
        lastSynced = budgetId
        syncs++
    }
}

/**
 * Keeps the new recovery key, with the old one as the fallback a key replacement uses and the new key's id marked
 * pending, before the server is asked. A start over still pending from before is settled first. Only a definite refusal
 * puts the old keys back, remembering the key another device started over with; after a failure whose outcome is
 * unknown, [settleStartOver] decides on the next contact.
 */
internal suspend fun replaceKeysToStartOver(
    keyring: PlanningKeyring,
    sync: PlanningSync,
    budgetId: String,
    stuckOn: String,
): PlanningStartOver {
    if (settleStartOver(keyring, sync, budgetId)) return PlanningStartOver.DONE
    if (keyring.pendingStartOver(budgetId) != null) return PlanningStartOver.NO_SHARED_KEY
    val oldRecovery = keyring.recoveryKey(budgetId)
    val oldPrevious = keyring.previousRecoveryKey(budgetId)
    val oldMark = keyring.startOverMark(budgetId)
    val newRecovery = PlanningCipher.newKey()
    val newKey = PlanningCipher.newKey()
    keyring.setPreviousRecoveryKey(budgetId, oldRecovery)
    keyring.setRecoveryKey(budgetId, newRecovery)
    keyring.setStartOverMark(budgetId, StartOverMark.Pending(PlanningKeys.keyId(newKey)))
    val restore = { mark: StartOverMark? ->
        keyring.setRecoveryKey(budgetId, oldRecovery)
        keyring.setPreviousRecoveryKey(budgetId, oldPrevious)
        keyring.setStartOverMark(budgetId, mark)
    }
    val secrets = listOfNotNull(oldRecovery, oldPrevious)
    val refused =
        try {
            sync.startOver(keyring.key(budgetId), newKey, newRecovery, stuckOn, secrets) { keyring.replaceKey(budgetId, it) }
        } catch (unsupported: PlanningResetUnsupportedException) {
            restore(oldMark)
            throw unsupported
        }
    if (refused != null) {
        restore(if (refused.reason == PlanningStartOverRefusal.CHANGED) StartOverMark.Refused(refused.sharedKeyId) else oldMark)
        return when (refused.reason) {
            PlanningStartOverRefusal.CHANGED -> PlanningStartOver.CHANGED_ELSEWHERE
            PlanningStartOverRefusal.OPENS -> PlanningStartOver.OPENS_HERE
            PlanningStartOverRefusal.NO_KEY -> PlanningStartOver.NO_SHARED_KEY
        }
    }
    keyring.setPreviousRecoveryKey(budgetId, null)
    keyring.setStartOverMark(budgetId, null)
    return PlanningStartOver.DONE
}

/**
 * Settles a start over whose outcome this device never heard. This device keeps the new key before it asks the server,
 * so while its own key isn't the pending one the request was never sent and the previous recovery key returns. Otherwise,
 * when the server holds the key it asked for, the new recovery key stays, still needing saving, the old key's files go,
 * and true comes back; when it holds another key, the previous recovery key returns; with no shared key to tell by,
 * everything stays pending, and this sync shares this device's key under the new recovery key.
 */
internal suspend fun settleStartOver(
    keyring: PlanningKeyring,
    sync: PlanningSync,
    budgetId: String,
): Boolean {
    val pending = keyring.pendingStartOver(budgetId) ?: return false
    val sent = PlanningKeys.keyId(keyring.key(budgetId)) == pending
    val took = if (sent) sync.settleStartOver(pending) ?: return false else false
    if (!took) keyring.previousRecoveryKey(budgetId)?.let { keyring.setRecoveryKey(budgetId, it) }
    keyring.setPreviousRecoveryKey(budgetId, null)
    keyring.setStartOverMark(budgetId, null)
    return took
}
