package app.tandemforactual.ui.core.session.planning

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
    UPDATE_SERVER,
    FAILED,
}

/**
 * Starts planning sync over without the recovery key, for when no device left can unwrap the shared planning key: a
 * new planning key and recovery key replace the old ones, everything synced under the old key is dropped, and this
 * device's planning records are re-sealed and sent again.
 */
internal suspend fun startPlanningOver(
    route: PlanningSyncRoute,
    keyring: PlanningKeyring,
    budgetId: String,
    open: (PlanningTransport) -> PlanningSync,
): PlanningStartOver {
    var outcome = PlanningStartOver.FAILED
    try {
        route.run(budgetId) { transport ->
            outcome = withContext(Dispatchers.Default) { replaceKeys(keyring, open(transport), budgetId) }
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

private suspend fun replaceKeys(
    keyring: PlanningKeyring,
    sync: PlanningSync,
    budgetId: String,
): PlanningStartOver {
    val oldRecovery = keyring.recoveryKey(budgetId)
    val newRecovery = PlanningCipher.newKey()
    keyring.setRecoveryKey(budgetId, newRecovery)
    val done =
        try {
            sync.startOver(keyring.key(budgetId), PlanningCipher.newKey(), newRecovery) { keyring.replaceKey(budgetId, it) }
        } catch (error: Exception) {
            keyring.setRecoveryKey(budgetId, oldRecovery)
            throw error
        }
    if (!done) keyring.setRecoveryKey(budgetId, oldRecovery)
    return if (done) PlanningStartOver.DONE else PlanningStartOver.FAILED
}
