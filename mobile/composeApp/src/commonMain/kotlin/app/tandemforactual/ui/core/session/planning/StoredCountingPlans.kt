package app.tandemforactual.ui.core.session.planning

import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.planning.CountingPlan
import app.tandemforactual.data.planning.PlanningCipher
import app.tandemforactual.data.planning.PlanningStore
import app.tandemforactual.data.planning.countingPlan
import app.tandemforactual.data.planning.monthStartOf
import app.tandemforactual.data.store.ReadingOnly
import app.tandemforactual.ui.core.format.platformCurrencyCode
import app.tandemforactual.ui.core.session.DeviceCredentialStore
import app.tandemforactual.ui.core.session.PlanningKeyring

/**
 * The budget's [CountingPlan] for widgets, watches and the assistant, which run without a session, from [planningDatabase]:
 * the encrypted budget's own one, or the main one. Until this device holds the planning key it's Actual's own counting.
 * Until the budget's display settings are synced it counts in the phone's currency, as the app does.
 */
object StoredCountingPlans {
    suspend fun read(
        planningDatabase: TandemDatabase,
        planningKeys: DeviceCredentialStore?,
        budgetId: String,
        preferences: Map<String, String>,
    ): CountingPlan {
        val monthStart = monthStartOf(preferences)
        val currency = platformCurrencyCode()
        val key = PlanningKeyring(planningKeys).existingKey(budgetId) ?: return CountingPlan.actual(monthStart, currency)
        return PlanningStore(planningDatabase.planningRecordDao(), budgetId, PlanningCipher(key), writeLock = ReadingOnly) { 0L }
            .countingPlan(monthStart, currency)
    }
}
