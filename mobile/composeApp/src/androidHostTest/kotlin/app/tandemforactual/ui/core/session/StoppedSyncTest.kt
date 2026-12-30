package app.tandemforactual.ui.core.session

import app.tandemforactual.api.client.BudgetCatalogItem
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.store.AppPreferencesStore
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.markSyncFailed
import app.tandemforactual.data.store.markSyncStarted
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class StoppedSyncTest {
    @Test
    fun onlyASyncThatFailedMarksItsBudgetForAttention() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 1_000L }
                seedCachedBudget(repository, AppPreferencesStore(database), withPendingWrite = false, saveOwner = false)
                val session =
                    TandemMobileSession(TandemApiClient(), database, { 1_000L }, memoryCredentialStore(null))
                session.budgets = listOf(BudgetCatalogItem("budget-1", "Household", isEncrypted = false))

                repository.markSyncFailed("budget-1", "sync-cancelled")
                assertFalse(session.budgetSyncOverview("budget-2").single().failed)

                repository.markSyncFailed("budget-1", "network-error")
                assertTrue(session.budgetSyncOverview("budget-2").single().failed)

                repository.markSyncStarted("budget-1")
                assertFalse(session.budgetSyncOverview("budget-2").single().failed)

                repository.markSyncFailed("budget-1", "sync-cancelled")
                assertTrue(session.budgetSyncOverview("budget-2").single().failed)
                session.stopWork()
            } finally {
                database.close()
            }
        }
}
