package app.tandemforactual.ui.core.session

import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.planning.PlanningCipher
import app.tandemforactual.data.planning.PlanningStore
import app.tandemforactual.ui.MemoryCredentialStore
import app.tandemforactual.ui.newPlanningTestDatabase
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Older automatic backups are deleted only once the new file reads back. */
@RunWith(RobolectricTestRunner::class)
class AutomaticBackupCheckTest {
    private val older = (10..17).map { AutomaticBackups.fileName("Household", "b1", "2026-12-$it-0900", false) }

    private class Folder(
        older: List<String>,
        private val readsBack: Boolean,
    ) : BackupFolderAccess {
        val files = older.toMutableList()

        override suspend fun save(
            name: String,
            bytes: ByteArray,
        ) {
            files += name
        }

        override fun names(): List<String> = files

        override fun holds(
            name: String,
            bytes: ByteArray,
        ): Boolean = readsBack

        override fun delete(name: String) {
            files -= name
        }
    }

    private class Platform(
        private val folder: Folder,
        private val vault: Boolean = false,
    ) : AutomaticBackupPlatform {
        override fun storedSession(): String? = null

        override fun backgroundPassword(budgetId: String): String? = null

        override fun passphrase(): String? = null

        override fun planningKeys(): DeviceCredentialStore = error("not reached")

        override fun apiClient(): TandemApiClient = error("not reached")

        override suspend fun openVault(
            budgetId: String,
            password: String,
        ): TandemDatabase? = null

        override fun hasVault(budgetId: String): Boolean = vault

        override fun folder(location: String): BackupFolderAccess = folder

        override val queueWebDav: (suspend (String, String, String, ByteArray) -> Unit)? = null

        override fun stamp(): String = "2026-12-31-0900"
    }

    private fun delivered(folder: Folder): AutomaticBackupResult =
        runBlocking {
            deliver(
                AutomaticBackupSettings(enabled = true, folder = "content://backups"),
                BackupBudget("b1", "Household", encrypted = false),
                "PK".encodeToByteArray(),
                null,
                Platform(folder),
            )
        }

    @Test
    fun aFileThatDoesntReadBackIsRemovedAndEveryOlderOneKept() {
        val folder = Folder(older, readsBack = false)
        val result = delivered(folder)
        assertEquals(AutomaticBackupResult.Outcome.FAILED, result.outcome)
        assertEquals(BackupProblem.CHECK, result.problem)
        assertEquals(older, folder.files)
    }

    @Test
    fun aFileThatReadsBackLetsTheOldestGo() {
        val folder = Folder(older, readsBack = true)
        assertEquals(AutomaticBackupResult.Outcome.SAVED, delivered(folder).outcome)
        assertEquals(7, folder.files.size)
        assertTrue(folder.files.any { "2026-12-31" in it })
    }

    @Test
    fun anEarlierBackupOfTheSameMinuteIsNeverWrittenOverOrDeleted() {
        val earlier = AutomaticBackups.fileName("Household", "b1", "2026-12-31-0900", false)
        val folder = Folder(listOf(earlier), readsBack = false)
        assertEquals(BackupProblem.CHECK, delivered(folder).problem)
        assertEquals(listOf(earlier), folder.files)

        val next = Folder(listOf(earlier), readsBack = true)
        delivered(next)
        assertEquals(listOf(earlier, earlier.replace(".zip", "-2.zip")), next.files)
    }

    @Test
    fun aVaultThatDoesntOpenWithThePasswordStopsTheBackup() =
        runBlocking {
            val database = newPlanningTestDatabase()
            try {
                val refused =
                    assertFailsWith<BackupProblemException> {
                        backup(
                            database,
                            TandemApiClient(),
                            Platform(Folder(older, readsBack = true), vault = true),
                            BackupBudget("b1", "Household", encrypted = true),
                            "a password the vault doesn't take",
                            "passphrase",
                        )
                    }
                assertEquals(BackupProblem.PLANS, refused.problem)
            } finally {
                database.close()
            }
        }

    @Test
    fun plansWithoutTheirKeyStopTheBackupInsteadOfBeingLeftOut() =
        runBlocking {
            val database = newPlanningTestDatabase()
            try {
                PlanningStore(database.planningRecordDao(), "b1", PlanningCipher(PlanningCipher.newKey())) { 1L }
                    .put("goal-1", "planning.savings_goal", buildJsonObject { put("name", "Holiday") })
                val refused =
                    assertFailsWith<BackupProblemException> {
                        AutomaticBackups.build(
                            TandemApiClient(),
                            database,
                            MemoryCredentialStore(),
                            "b1",
                            null,
                            "Household",
                            null,
                        ) { 1L }
                    }
                assertEquals(BackupProblem.PLANS, refused.problem)
            } finally {
                database.close()
            }
        }

    @Test
    fun whatABackupDoesntHoldIsKeptWithItsResult() {
        val result = AutomaticBackupResult(AutomaticBackupResult.Outcome.SAVED, photosLeftOut = 3, unsent = 2)
        assertEquals(result, AutomaticBackupResult.decode(result.encode()))
        assertEquals(2, backupGaps(result.photosLeftOut, result.unsent).size)
        assertEquals(0, backupGaps(0, 0).size)
    }
}
