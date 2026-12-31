package app.tandemforactual.ui.app.shell

import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.database.BudgetSyncStateEntity
import app.tandemforactual.ui.core.session.ChangedCopy
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.budget.restoreBudgetReorderQueue
import app.tandemforactual.ui.core.session.refreshUnsentInCopy
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.MainCloudStatus
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.runBlocking
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class MainCloudStatusTest {
    @Test
    fun theCloudSaysSyncedOnlyOnceTheCopyIsReadAndHoldsNothing() {
        val session = TandemMobileSession(TandemApiClient(), null, { 0L })
        session.isRestoringStoredSession = true
        session.localSyncState = BudgetSyncStateEntity("budget-1", "generation-1", null, "SUCCEEDED", 1L, 1L, null)
        val state = AppState().apply { selectedBudgetId = "budget-1" }

        assertEquals(MainCloudStatus.SYNCING, mainCloudStatus(state, session, deviceOffline = false))

        session.unsentInCopy = mapOf("budget-1" to 0)

        // The stored queue may still hold a change.
        assertEquals(MainCloudStatus.SYNCING, mainCloudStatus(state, session, deviceOffline = false))

        runBlocking { session.budgetQueue.restoreBudgetReorderQueue() }

        assertEquals(MainCloudStatus.SYNCED, mainCloudStatus(state, session, deviceOffline = false))

        session.unsentInCopy = mapOf("budget-1" to 2)

        assertEquals(MainCloudStatus.WAITING, mainCloudStatus(state, session, deviceOffline = false))
    }

    @Test
    fun aCopyThatCannotBeReadLeavesTheCloudSavedHereAndNotSyncing() {
        val session = TandemMobileSession(TandemApiClient(budgetFiles = ChangedCopy(readable = false)), null, { 0L })
        session.isRestoringStoredSession = true
        session.localSyncState = BudgetSyncStateEntity("budget-1", "generation-1", null, "SUCCEEDED", 1L, 1L, null)
        val state = AppState().apply { selectedBudgetId = "budget-1" }

        runBlocking {
            session.budgetQueue.restoreBudgetReorderQueue()
            session.refreshUnsentInCopy("budget-1")
        }

        assertEquals(MainCloudStatus.SAVED_HERE, mainCloudStatus(state, session, deviceOffline = false))
    }
}
