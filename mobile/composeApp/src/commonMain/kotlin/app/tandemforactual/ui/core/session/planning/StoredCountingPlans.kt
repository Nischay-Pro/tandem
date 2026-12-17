package app.tandemforactual.ui.core.session.planning

import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.planning.CountingPlan
import app.tandemforactual.data.planning.PlanningCipher
import app.tandemforactual.data.planning.PlanningStore
import app.tandemforactual.data.planning.countingPlan
import app.tandemforactual.data.planning.monthStartOf
import app.tandemforactual.data.store.ReadingOnly
import app.tandemforactual.ui.core.session.DeviceCredentialStore
import app.tandemforactual.ui.core.session.PlanningKeyring

/**
 * The budget's [CountingPlan] for widgets, watches and the assistant, which run without a session, from [planningDatabase]:
 * the encrypted budget's own one, or the main one. Until this device holds the planning key it's Actual's own counting.
 */
object StoredCountingPlans {
    suspend fun read(
        planningDatabase: TandemDatabase,
        planningKeys: DeviceCredentialStore?,
        budgetId: String,
        preferences: Map<String, String>,
    ): CountingPlan {
        val monthStart = monthStartOf(preferences)
        val key = PlanningKeyring(planningKeys).existingKey(budgetId) ?: return CountingPlan.actual(monthStart)
        return PlanningStore(planningDatabase.planningRecordDao(), budgetId, PlanningCipher(key), writeLock = ReadingOnly) { 0L }
            .countingPlan(monthStart)
    }
}
