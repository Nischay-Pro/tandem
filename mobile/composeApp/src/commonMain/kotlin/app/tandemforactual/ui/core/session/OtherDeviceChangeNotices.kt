package app.tandemforactual.ui.core.session

import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.api.client.budgetChangeHistory
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.planning.PlanningCipher
import app.tandemforactual.data.planning.PlanningStore
import app.tandemforactual.data.planning.deviceNames
import app.tandemforactual.data.store.AppPreferencesStore
import app.tandemforactual.data.store.LocalAlert
import app.tandemforactual.data.store.ReadingOnly
import app.tandemforactual.data.store.otherDeviceChangesAlert
import kotlinx.coroutines.flow.first

/** Notices of edits other devices made to the budget, for background sync on either platform. */
object OtherDeviceChangeNotices {
    /**
     * The edits other devices made since the last check, or null when there are none or the history can't be read. Device
     * names come from [planningDatabase], the encrypted budget's own one or the main one.
     */
    suspend fun alert(
        database: TandemDatabase,
        planningDatabase: TandemDatabase,
        planningKeys: DeviceCredentialStore?,
        client: TandemApiClient,
        budgetId: String,
        password: String?,
    ): LocalAlert? {
        val history = runCatchingExceptCancellation { client.budgetChangeHistory(budgetId, password) }.getOrNull() ?: return null
        val names =
            PlanningKeyring(planningKeys).existingKey(budgetId)?.let { key ->
                PlanningStore(planningDatabase.planningRecordDao(), budgetId, PlanningCipher(key), writeLock = ReadingOnly) { 0L }
                    .deviceNames()
                    .first()
                    .associate { it.node to it.name }
            }
        return otherDeviceChangesAlert(AppPreferencesStore(database), budgetId, history.deviceNode, history.changes, names.orEmpty())
    }
}
