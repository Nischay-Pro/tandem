package app.tandemforactual.ui.core.session.planning

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.tandemforactual.data.planning.PlanningCipher
import app.tandemforactual.data.planning.PlanningResetUnsupportedException
import app.tandemforactual.data.planning.PlanningSync
import app.tandemforactual.data.planning.PlanningTransport
import app.tandemforactual.ui.core.session.PlanningKeyring
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal enum class PlanningStartOver {
    DONE,
    CHANGED_ELSEWHERE,
    UPDATE_SERVER,
    FAILED,
}

/** What this device learned about each budget's shared planning key from its own planning syncs. */
internal class PlanningKeyStatus {
    private val stuck = mutableStateMapOf<String, String>()

    /** The budget whose planning details last synced here. */
    var lastSynced by mutableStateOf<String?>(null)
        private set

    /** The id of the shared key this device couldn't unwrap for [budgetId], or null when it isn't stuck. */
    fun stuckOn(budgetId: String): String? = stuck[budgetId]

    fun couldNotUnwrap(
        budgetId: String,
        keyId: String,
    ) {
        stuck[budgetId] = keyId
    }

    fun synced(budgetId: String) {
        stuck.remove(budgetId)
        lastSynced = budgetId
    }
}

/**
 * Starts planning sync over without the recovery key, for when no device left can unwrap the shared key [stuckOn]. The
 * new recovery key is kept before the server is asked, with the old one as the fallback a key replacement uses, so
 * whatever happens to the request this device holds the secret the shared key ends up wrapped under.
 */
internal suspend fun startPlanningOver(
    route: PlanningSyncRoute,
    keyring: PlanningKeyring,
    budgetId: String,
    stuckOn: String,
    open: (PlanningTransport) -> PlanningSync,
): PlanningStartOver {
    var outcome = PlanningStartOver.FAILED
    try {
        route.run(budgetId) { transport ->
            outcome = withContext(Dispatchers.Default) { replaceKeys(keyring, open(transport), budgetId, stuckOn) }
        }
    } catch (error: CancellationException) {
        throw error
    } catch (_: PlanningResetUnsupportedException) {
        outcome = PlanningStartOver.UPDATE_SERVER
    } catch (_: Exception) {
        outcome = PlanningStartOver.FAILED
    }
    return outcome
}

/**
 * Keeps the new recovery key first. Only a definite refusal puts the old one back; after a failure whose outcome is
 * unknown the old one stays as the fallback, which the next sync uses if the server never took the new key.
 */
private suspend fun replaceKeys(
    keyring: PlanningKeyring,
    sync: PlanningSync,
    budgetId: String,
    stuckOn: String,
): PlanningStartOver {
    val oldRecovery = keyring.recoveryKey(budgetId)
    val oldPrevious = keyring.previousRecoveryKey(budgetId)
    val newRecovery = PlanningCipher.newKey()
    keyring.setPreviousRecoveryKey(budgetId, oldRecovery)
    keyring.setRecoveryKey(budgetId, newRecovery)
    val secrets = listOfNotNull(oldRecovery, oldPrevious)
    val restore = {
        keyring.setRecoveryKey(budgetId, oldRecovery)
        keyring.setPreviousRecoveryKey(budgetId, oldPrevious)
    }
    val done =
        try {
            sync.startOver(
                keyring.key(budgetId),
                PlanningCipher.newKey(),
                newRecovery,
                stuckOn,
                secrets,
            ) { keyring.replaceKey(budgetId, it) }
        } catch (unsupported: PlanningResetUnsupportedException) {
            restore()
            throw unsupported
        }
    if (!done) {
        restore()
        return PlanningStartOver.CHANGED_ELSEWHERE
    }
    keyring.setPreviousRecoveryKey(budgetId, null)
    return PlanningStartOver.DONE
}
