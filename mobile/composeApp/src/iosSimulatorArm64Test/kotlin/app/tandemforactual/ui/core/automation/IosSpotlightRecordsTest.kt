package app.tandemforactual.ui.core.automation

import app.tandemforactual.data.store.AppPreferencesStore
import app.tandemforactual.ui.core.platform.iosTandemDatabase
import kotlin.test.Test
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking

class IosSpotlightRecordsTest {
    @Test
    fun spotlightGetsNoNamesWithoutReadsOrFromAnEncryptedOrLockedBudget() =
        runBlocking {
            val store = AppPreferencesStore(iosTandemDatabase)
            val open = mapOf("selectedBudgetId" to "budget-1", AutomationAccess.READS to "true")
            listOf(
                open - AutomationAccess.READS + (AutomationAccess.WRITES to "true"),
                open + ("selectedBudgetEncrypted" to "true"),
                open + ("biometricLockEnabled" to "true"),
                open + ("privacyModeEnabled" to "true"),
            ).forEach { saved ->
                store.save(saved)
                val records = CompletableDeferred<AutomationRecords>()
                IosAutomationReads.spotlightRecords { records.complete(it) }
                assertTrue(records.await().accounts.isEmpty() && records.await().categories.isEmpty(), "for $saved")
            }
            store.save(emptyMap())
        }
}
