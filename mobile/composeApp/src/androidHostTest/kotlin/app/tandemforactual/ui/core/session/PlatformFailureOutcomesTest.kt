package app.tandemforactual.ui.core.session

import android.database.sqlite.SQLiteFullException
import app.tandemforactual.data.store.AppPreferencesStore
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.planning.planningSyncOutcome
import app.tandemforactual.ui.core.state.PlanningSyncStatus
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_discard_unconfirmed
import java.security.KeyStoreException
import java.security.ProviderException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.runBlocking
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PlatformFailureOutcomesTest {
    @Test
    fun discardingAnUncertainWriteTheServerCannotConfirmSaysSo() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 1_000L }
                seedCachedBudget(repository, AppPreferencesStore(database), withPendingWrite = false)
                database.outboxDao().put(pendingTransactionWrite(status = "uncertain", serverOperationId = "server-1"))
                val session = signedOutSession(database)

                session.conflicts.discardWrite("budget-1", "operation-1")

                assertEquals(uiText(Res.string.session_discard_unconfirmed), session.conflicts.uncertainWriteCheckError)
                assertEquals("operation-1", session.conflicts.uncertainWriteCheckErrorOperationId)
            } finally {
                database.close()
            }
        }

    @Test
    fun aRevokedBackupFolderIsTheFolderProblemAndWebDavStillQueues() =
        runBlocking {
            val result =
                AutomaticBackupResult.deliver(
                    toFolder = { throw SecurityException("folder access revoked") },
                    queueWebDav = {},
                )

            assertEquals(AutomaticBackupResult.Outcome.SAVED, result.outcome)
            assertEquals(BackupProblem.FOLDER, result.problem)
            assertEquals(emptySet<BackupDestination>(), result.savedTo)
            assertEquals(setOf(BackupDestination.WEBDAV), result.waiting)
        }

    @Test
    fun securityErrorsAfterTheFolderCheckLeavePlanningSyncWaiting() =
        runBlocking {
            assertEquals(PlanningSyncStatus.WAITING, planningSyncOutcome { throw SecurityException("folder access revoked") })
        }

    @Test
    fun sqlCipherErrorsOutsideAndroidxLeavePlanningSyncWaiting() =
        runBlocking {
            assertEquals(PlanningSyncStatus.WAITING, planningSyncOutcome { throw SQLiteFullException("database or disk is full") })
        }

    @Test
    fun keystoreErrorsLeavePlanningSyncWaiting() =
        runBlocking {
            assertEquals(PlanningSyncStatus.WAITING, planningSyncOutcome { throw KeyStoreException("key unavailable") })
            assertEquals(PlanningSyncStatus.WAITING, planningSyncOutcome { throw ProviderException("keystore unavailable") })
        }
}
