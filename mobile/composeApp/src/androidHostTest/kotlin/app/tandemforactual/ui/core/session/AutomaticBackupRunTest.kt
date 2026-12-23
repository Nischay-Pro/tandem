package app.tandemforactual.ui.core.session

import androidx.room3.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.store.AppPreferencesStore
import app.tandemforactual.ui.BACKUP_NOW
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.runBlocking
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AutomaticBackupRunTest {
    private class SignedOut(
        private val session: String? = null,
    ) : AutomaticBackupPlatform {
        override fun storedSession(): String? = session

        override fun backgroundPassword(budgetId: String): String? = null

        override fun passphrase(): String? = null

        override fun planningKeys(): DeviceCredentialStore = error("not reached")

        override fun apiClient(): TandemApiClient = error("not reached")

        override suspend fun openVault(
            budgetId: String,
            password: String,
        ): TandemDatabase? = null

        override fun folder(location: String): BackupFolderAccess = error("not reached")

        override val queueWebDav: (suspend (String, String, String, ByteArray) -> Unit)? = null

        override fun stamp(): String = "2026-11-30-1200"
    }

    @Test
    fun nothingRunsUntilABackupIsDue() =
        withDatabase { database ->
            assertNull(runAutomaticBackup(database, SignedOut(), BACKUP_NOW))
            val store = AppPreferencesStore(database)
            store.putValue(AutomaticBackupSettings.ENABLED, "true")
            store.putValue(AutomaticBackupSettings.FOLDER, "content://backups")
            store.putValue(AutomaticBackupSettings.LAST_RUN, (BACKUP_NOW - 60_000).toString())
            store.putValue(AutomaticBackupSettings.LAST_DESTINATION, "content://backups")
            assertNull(runAutomaticBackup(database, SignedOut(), BACKUP_NOW))
        }

    @Test
    fun aNewFolderGetsItsBackupBeforeTheIntervalIsOver() =
        withDatabase { database ->
            val store = AppPreferencesStore(database)
            store.putValue(AutomaticBackupSettings.ENABLED, "true")
            store.putValue(AutomaticBackupSettings.LAST_RUN, (BACKUP_NOW - 60_000).toString())
            store.putValue(AutomaticBackupSettings.LAST_DESTINATION, "content://old")
            store.putValue(AutomaticBackupSettings.FOLDER, "content://new")
            assertEquals(AutomaticBackupResult.skipped(BackupProblem.NO_BUDGET), runAutomaticBackup(database, SignedOut(), BACKUP_NOW))
        }

    @Test
    fun aFirstFolderGetsItsBackupAtOnce() =
        withDatabase { database ->
            val store = AppPreferencesStore(database)
            store.putValue(AutomaticBackupSettings.ENABLED, "true")
            assertNull(runAutomaticBackup(database, SignedOut(), BACKUP_NOW))
            assertNull(store.read()[AutomaticBackupSettings.LAST_RUN])
            assertNull(store.read()[AutomaticBackupResult.KEY])

            store.putValue(AutomaticBackupSettings.FOLDER, "content://new")
            val second = runAutomaticBackup(database, SignedOut(), BACKUP_NOW + 1_000)

            assertEquals(AutomaticBackupResult.skipped(BackupProblem.NO_BUDGET), second)
            assertEquals(second, AutomaticBackupResult.decode(store.read()[AutomaticBackupResult.KEY]))
        }

    @Test
    fun anUpdateWithoutARecordedDestinationDoesNotMakeAnExtraBackup() =
        withDatabase { database ->
            val store = AppPreferencesStore(database)
            store.putValue(AutomaticBackupSettings.ENABLED, "true")
            store.putValue(AutomaticBackupSettings.FOLDER, "content://backups")
            store.putValue(AutomaticBackupSettings.LAST_RUN, (BACKUP_NOW - 60_000).toString())
            store.putValue(AutomaticBackupSettings.LAST_MADE, (BACKUP_NOW - 60_000).toString())
            assertNull(runAutomaticBackup(database, SignedOut(), BACKUP_NOW))
        }

    @Test
    fun twoChecksAtOnceNeverRunTogether() =
        withDatabase { database ->
            val store = AppPreferencesStore(database)
            store.putValue(AutomaticBackupSettings.ENABLED, "true")
            store.putValue(AutomaticBackupSettings.FOLDER, "content://backups")
            store.putValue("selectedBudgetId", "budget")
            val inside = AtomicInteger()
            val most = AtomicInteger()
            val secondArrived = CountDownLatch(1)
            val platform =
                object : AutomaticBackupPlatform by SignedOut("session") {
                    override fun storedSession(): String? {
                        val now = inside.incrementAndGet()
                        most.accumulateAndGet(now, ::maxOf)
                        if (now == 2) secondArrived.countDown() else secondArrived.await(1, TimeUnit.SECONDS)
                        inside.decrementAndGet()
                        return "session"
                    }
                }
            coroutineScope {
                List(2) { async(Dispatchers.Default) { runAutomaticBackup(database, platform, BACKUP_NOW) } }.awaitAll()
            }
            assertEquals(1, most.get())
        }

    @Test
    fun aDueBackupWithoutABudgetOrSessionIsSkippedAndRecorded() =
        withDatabase { database ->
            val store = AppPreferencesStore(database)
            store.putValue(AutomaticBackupSettings.ENABLED, "true")
            store.putValue(AutomaticBackupSettings.FOLDER, "content://backups")
            val noBudget = runAutomaticBackup(database, SignedOut(), BACKUP_NOW)
            assertEquals(AutomaticBackupResult.skipped(BackupProblem.NO_BUDGET), noBudget)
            assertEquals(noBudget, AutomaticBackupResult.decode(store.read()[AutomaticBackupResult.KEY]))
            store.putValue("selectedBudgetId", "budget")
            assertEquals(
                AutomaticBackupResult.skipped(BackupProblem.SIGNED_OUT),
                runAutomaticBackup(database, SignedOut(), BACKUP_NOW),
            )
        }

    @Test
    fun anUnexpectedFailureIsRecordedAsFailed() =
        withDatabase { database ->
            val store = AppPreferencesStore(database)
            store.putValue(AutomaticBackupSettings.ENABLED, "true")
            store.putValue(AutomaticBackupSettings.FOLDER, "content://backups")
            store.putValue("selectedBudgetId", "budget")
            assertEquals(AutomaticBackupResult.failed(BackupProblem.BACKUP), runAutomaticBackup(database, SignedOut("session"), BACKUP_NOW))
        }

    private fun withDatabase(block: suspend (TandemDatabase) -> Unit) =
        runBlocking {
            val database =
                Room
                    .inMemoryDatabaseBuilder<TandemDatabase>()
                    .setDriver(AndroidSQLiteDriver())
                    .setQueryCoroutineContext(Dispatchers.IO)
                    .build()
            try {
                block(database)
            } finally {
                database.close()
            }
        }
}
