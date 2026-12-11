package app.tandemforactual.ui.core.session.planning

import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.planning.PlanningResetUnsupportedException
import app.tandemforactual.ui.core.session.runCatchingExceptCancellation
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Starting planning sync over without the recovery key, for when no device left can unwrap the shared key. */
internal class PlanningStartOverController(
    private val apiClient: TandemApiClient,
    private val planning: PlanningController,
) {
    /** Whether the chosen extension service is known to be too old to start planning sync over. */
    val needsServerUpdate: Boolean
        get() = planning.route.access?.backend == PlanningSyncBackend.GATEWAY && apiClient.extensionKeyReset == false

    /**
     * Starts over, keeping this device's records, only for a budget whose shared key this device failed to unwrap and
     * that the Actual server, asked just now, lists as unencrypted. Once the server has been asked, leaving the screen
     * can't cut it short.
     */
    suspend fun start(budgetId: String): PlanningStartOver {
        val stuckOn = planning.keyStatus.stuckOn(budgetId)
        if (stuckOn == null || !planning.keyStatus.canStartOver(budgetId) || !planning.hasDatabase) return PlanningStartOver.FAILED
        if (planning.writableStore(budgetId) == null) return PlanningStartOver.FAILED
        val encrypted = encryptedOnServer(budgetId) ?: return PlanningStartOver.NEEDS_SERVER
        if (encrypted || apiClient.budgetSecret(budgetId) != null) return PlanningStartOver.FAILED
        val outcome =
            withContext(NonCancellable) {
                planningExchangeLock
                    .withLock { replaceKeys(budgetId, stuckOn) }
                    .also { if (it == PlanningStartOver.DONE) planning.keyring.takeRecoveryKeyPrompt(budgetId) }
            }
        if (outcome != PlanningStartOver.UPDATE_SERVER) planning.sync(budgetId)
        if (outcome == PlanningStartOver.CHANGED_ELSEWHERE) planning.keyStatus.startedOverElsewhere(budgetId)
        return outcome
    }

    /** Whether the Actual server's budget list, fetched now, marks [budgetId] encrypted; null when it can't say. */
    private suspend fun encryptedOnServer(budgetId: String): Boolean? =
        runCatchingExceptCancellation { apiClient.listBudgets() }
            .getOrNull()
            ?.firstOrNull { it.budgetId == budgetId }
            ?.isEncrypted

    private suspend fun replaceKeys(
        budgetId: String,
        stuckOn: String,
    ): PlanningStartOver {
        var outcome = PlanningStartOver.FAILED
        try {
            planning.route.run(budgetId) { transport ->
                outcome =
                    withContext(Dispatchers.Default) {
                        replaceKeysToStartOver(planning.keyring, planning.planningSync(budgetId, transport), budgetId, stuckOn)
                    }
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
}
