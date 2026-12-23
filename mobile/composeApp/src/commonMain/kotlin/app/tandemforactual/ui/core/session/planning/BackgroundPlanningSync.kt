package app.tandemforactual.ui.core.session.planning

import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.api.client.WebDavClient
import app.tandemforactual.api.client.budgetSecret
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.planning.PlanningFolder
import app.tandemforactual.data.planning.PlanningSync
import app.tandemforactual.data.store.WriteLock
import app.tandemforactual.data.store.reasonFor
import app.tandemforactual.data.store.stopIfErasedSince
import app.tandemforactual.ui.core.session.DeviceCredentialStore
import app.tandemforactual.ui.core.session.PlanningKeyring
import app.tandemforactual.ui.core.session.expectedResult
import app.tandemforactual.ui.core.state.PlanningSyncStatus
import kotlin.time.Duration
import kotlinx.coroutines.withTimeoutOrNull

/** The budget background sync just synced, and the database its planning records live in. */
class BackgroundPlanningBudget(
    val client: TandemApiClient,
    val database: TandemDatabase,
    val budgetId: String,
    val encrypted: Boolean,
)

/**
 * Syncs planning details during background sync through the same route and saved choice the app uses. Anything not
 * available in the background, such as a locked key, is skipped quietly for the next sync in the app.
 */
class BackgroundPlanningSync(
    private val planningKeys: DeviceCredentialStore,
    private val webDavPassword: () -> String?,
    private val openFolder: (String) -> PlanningFolder,
    private val timeLimit: Duration,
    private val now: () -> Long,
) {
    /** The result, saved for Sync Center, or null when nothing ran: sync is off, the budget is read-only, or it was skipped. */
    suspend fun run(
        budget: BackgroundPlanningBudget,
        preferences: Map<String, String>,
        writeLock: WriteLock,
    ): PlanningSyncStatus? {
        val budgetId = budget.budgetId
        val saved = planningSyncAccess(preferences, webDavPassword, openFolder)
        val password = if (saved.backend == PlanningSyncBackend.WEBDAV) expectedResult { webDavPassword() } else null
        val access = saved.copy(webDavPassword = { password?.getOrNull() })
        val keyring = PlanningKeyring(planningKeys)
        val skip =
            access.backend == PlanningSyncBackend.OFF ||
                password?.isFailure == true ||
                !ready(budget, keyring, writeLock)
        if (skip || !planningExchangeLock.tryLock()) return null
        return try {
            val began = budget.client.signedInErasures
            stopIfErasedSince(began)
            withTimeoutOrNull(timeLimit) { endedByErase(began) { exchange(budget, access, keyring, writeLock) } }
                ?.also { LastPlanningSync.save(budget.database, budgetId, it) }
        } finally {
            planningExchangeLock.unlock()
        }
    }

    /** Whether the budget is writable and its planning key readable now; a locked device or key is left for later. */
    private suspend fun ready(
        budget: BackgroundPlanningBudget,
        keyring: PlanningKeyring,
        writeLock: WriteLock,
    ): Boolean =
        expectedResult {
            writeLock.reasonFor(budget.budgetId) == null &&
                keyring.existingKey(budget.budgetId) != null &&
                (!budget.encrypted || budget.client.budgetSecret(budget.budgetId) != null)
        }.getOrDefault(false)

    private suspend fun exchange(
        budget: BackgroundPlanningBudget,
        access: PlanningSyncAccess,
        keyring: PlanningKeyring,
        writeLock: WriteLock,
    ): PlanningSyncStatus {
        val route =
            PlanningSyncRoute(budget.client, { budget.database }, { keyring.key(it) }) { url, user, password ->
                WebDavClient.connect(url, user, password)
            }
        route.access = access
        val dao = budget.database.planningRecordDao()
        return planningSyncOutcome {
            route.run(budget.budgetId) { transport ->
                val sync = PlanningSync(dao, budget.budgetId, transport, writeLock = writeLock, now = now)
                exchangePlanning(budget.client, keyring, sync, budget.budgetId)
            }
        }
    }
}
