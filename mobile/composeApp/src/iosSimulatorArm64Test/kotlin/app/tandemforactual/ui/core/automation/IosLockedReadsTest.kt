package app.tandemforactual.ui.core.automation

import app.tandemforactual.data.store.AppPreferencesStore
import app.tandemforactual.ui.core.platform.iosTandemDatabase
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking

class IosLockedReadsTest {
    @Test
    fun readsOfALockedEncryptedBudgetAskToOpenTandemWithoutTheOptIn() =
        runBlocking {
            AppPreferencesStore(iosTandemDatabase).save(
                mapOf(
                    "selectedBudgetId" to "budget-1",
                    "selectedBudgetEncrypted" to "true",
                    AutomationAccess.READS to "true",
                    AutomationAccess.WRITES to "true",
                ),
            )
            val failure = CompletableDeferred<IosAutomationFailure?>()
            IosAutomationReads.leftToSpend("groceries", "Groceries", null) { _, error -> failure.complete(error) }
            val error = failure.await()
            assertEquals(AutomationErrorCode.BUDGET_LOCKED, error?.code)
            assertEquals("Open Tandem to unlock this budget.", error?.message)

            val records = CompletableDeferred<AutomationRecords>()
            IosAutomationReads.records(null) { records.complete(it) }
            assertTrue(records.await().accounts.isEmpty())
            assertTrue(records.await().categories.isEmpty())

            val cleared = CompletableDeferred<IosAutomationFailure?>()
            IosAutomation.markCleared("synced", null) { _, error -> cleared.complete(error) }
            assertEquals(AutomationErrorCode.BUDGET_LOCKED, cleared.await()?.code)
            AppPreferencesStore(iosTandemDatabase).save(emptyMap())
        }

    @Test
    fun askTandemGetsNoNamesUntilReadingNumbersIsAllowed() =
        runBlocking {
            val store = AppPreferencesStore(iosTandemDatabase)
            store.save(mapOf("selectedBudgetId" to "budget-1", AutomationAccess.WRITES to "true"))
            assertEquals(AutomationErrorCode.READS_OFF, questionNamesFailure()?.code)

            store.save(mapOf("selectedBudgetId" to "budget-1", AutomationAccess.READS to "true", "privacyModeEnabled" to "true"))
            assertEquals(AutomationErrorCode.AMOUNTS_HIDDEN, questionNamesFailure()?.code)
            store.save(emptyMap())
        }

    private suspend fun questionNamesFailure(): IosAutomationFailure? {
        val failure = CompletableDeferred<IosAutomationFailure?>()
        IosAutomationReads.questionNames(null) { _, error -> failure.complete(error) }
        return failure.await()
    }
}
