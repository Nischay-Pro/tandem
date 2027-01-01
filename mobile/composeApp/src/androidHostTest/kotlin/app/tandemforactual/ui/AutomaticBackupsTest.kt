package app.tandemforactual.ui

import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.AutomaticBackupResult
import app.tandemforactual.ui.core.session.AutomaticBackupSettings
import app.tandemforactual.ui.core.session.AutomaticBackups
import app.tandemforactual.ui.core.session.BackupDestination
import app.tandemforactual.ui.core.session.BackupProblem
import app.tandemforactual.ui.core.session.BackupSecrets
import app.tandemforactual.ui.core.session.DeviceCredentialStore
import app.tandemforactual.ui.core.session.SyncNetwork
import app.tandemforactual.ui.core.session.automaticBackupSummary
import app.tandemforactual.ui.core.session.staleBackupNote
import app.tandemforactual.ui.core.session.unusedBackupName
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_backup_problem_folder
import app.tandemforactual.ui.generated.resources.session_backup_problem_needs_passphrase
import app.tandemforactual.ui.generated.resources.session_backup_problem_signed_out
import app.tandemforactual.ui.generated.resources.session_backup_problem_webdav_password
import app.tandemforactual.ui.generated.resources.session_backup_stale_note
import app.tandemforactual.ui.generated.resources.session_backup_summary_failed
import app.tandemforactual.ui.generated.resources.session_backup_summary_folder_saved_webdav_failed
import app.tandemforactual.ui.generated.resources.session_backup_summary_folder_saved_webdav_waiting
import app.tandemforactual.ui.generated.resources.session_backup_summary_last_run
import app.tandemforactual.ui.generated.resources.session_backup_summary_last_run_in
import app.tandemforactual.ui.generated.resources.session_backup_summary_skipped
import app.tandemforactual.ui.generated.resources.session_backup_summary_webdav_waiting
import app.tandemforactual.ui.generated.resources.session_backup_summary_webdav_waiting_folder_failed
import app.tandemforactual.ui.generated.resources.session_backup_waiting_for_connection
import app.tandemforactual.ui.generated.resources.session_backup_waiting_for_wifi
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking

class AutomaticBackupsTest {
    private val on = AutomaticBackupSettings(enabled = true, intervalHours = 24, folder = "content://tree/Documents")
    private val hour = 3_600_000L

    @Test
    fun aNameAlreadyInTheFolderGetsTheNextNumber() {
        val name = "tandem-backup-home-0a0a0a0a-2026-12-31-0900.zip"
        val stem = name.removeSuffix(".zip")
        assertEquals(name, unusedBackupName(name, listOf("other.zip")))
        assertEquals("$stem-2.zip", unusedBackupName(name, listOf(name)))
        assertEquals("$stem-4.zip", unusedBackupName(name, listOf(name, "$stem-3.zip.partial")))
        val numbered = AutomaticBackups.fileName("Home", "a", "2026-12-31-0900", sealed = false)
        val second = unusedBackupName(numbered, listOf(numbered))
        assertEquals(listOf(numbered), AutomaticBackups.toDelete(listOf(numbered, second), "a", keep = 1, written = second))
    }

    @Test
    fun backsUpOnceTheIntervalPassesAndOnlyWithAFolder() {
        assertTrue(AutomaticBackups.due(on, null, 0))
        assertFalse(AutomaticBackups.due(on, 10 * hour, 33 * hour))
        assertTrue(AutomaticBackups.due(on, 10 * hour, 34 * hour))
        assertFalse(AutomaticBackups.due(on.copy(enabled = false), null, 0))
        assertFalse(AutomaticBackups.due(on.copy(folder = null), null, 0))
        assertTrue(AutomaticBackups.due(on.copy(folder = null, webDavUrl = "https://cloud.example/dav"), null, 0))
    }

    @Test
    fun backsUpAtOnceWhenBackupsGoSomewhereElse() {
        assertFalse(AutomaticBackups.due(on, 10 * hour, 11 * hour, on.destination))
        assertTrue(AutomaticBackups.due(on, 10 * hour, 11 * hour, "content://tree/Old"))
        assertTrue(AutomaticBackups.due(on, 10 * hour, 11 * hour, null))
        assertEquals("content://tree/Documents", on.destination)
        assertEquals("content://tree/Documents|https://cloud.example/dav", on.copy(webDavUrl = "https://cloud.example/dav").destination)
        assertEquals("https://cloud.example/dav", on.copy(folder = null, webDavUrl = "https://cloud.example/dav").destination)
        assertNull(on.copy(folder = null).destination)
    }

    @Test
    fun saysWhenTheNextBackupIsDue() {
        assertEquals(34 * hour, AutomaticBackups.nextDue(on, 10 * hour))
        assertNull(AutomaticBackups.nextDue(on, null))
        assertNull(AutomaticBackups.nextDue(on.copy(enabled = false), 10 * hour))
        assertNull(AutomaticBackups.nextDue(on.copy(folder = null), 10 * hour))
    }

    @Test
    fun aRunRemembersWhereItsBackupWent() {
        val saved = AutomaticBackupResult(AutomaticBackupResult.Outcome.SAVED, savedTo = setOf(BackupDestination.FOLDER))
        val waiting = AutomaticBackupResult(AutomaticBackupResult.Outcome.SAVED, waiting = setOf(BackupDestination.WEBDAV))
        val failed = AutomaticBackupResult.failed(BackupProblem.FOLDER)

        assertEquals("here", saved.preferences(5, "here")[AutomaticBackupSettings.LAST_DESTINATION])
        assertEquals("here", waiting.preferences(5, "here")[AutomaticBackupSettings.LAST_DESTINATION])
        assertNull(failed.preferences(5, "here")[AutomaticBackupSettings.LAST_DESTINATION])
        assertNull(saved.preferences(5)[AutomaticBackupSettings.LAST_DESTINATION])
    }

    @Test
    fun namesBackupsAndKeepsOnlyTheNewest() {
        assertEquals(
            "tandem-backup-our-home-9ba332f2-2026-11-24-0930.zip",
            AutomaticBackups.fileName("Our Home!", "id-1", "2026-11-24-0930", sealed = false),
        )
        assertEquals(
            "tandem-backup-budget-9ba332f2-2026-11-24-0930.tandembackup",
            AutomaticBackups.fileName("  ", "id-1", "2026-11-24-0930", sealed = true),
        )
        val names =
            listOf(
                "tandem-backup-our-home-9ba332f2-2026-11-20-0900.zip",
                "tandem-backup-our-home-9ba332f2-2026-11-22-0900.tandembackup",
                "tandem-backup-our-home-9ba332f2-2026-11-24-0900.zip",
                "tandem-backup-other-2026-11-01-0900.zip",
                "notes.txt",
            )
        assertEquals(
            listOf("tandem-backup-our-home-9ba332f2-2026-11-20-0900.zip"),
            AutomaticBackups.toDelete(names, "id-1", keep = 2, written = names[2]),
        )
        assertEquals(emptyList(), AutomaticBackups.toDelete(names, "id-1", keep = 7, written = names[2]))
    }

    @Test
    fun leavesOtherBudgetsBackupsAlone() {
        val olderSelected = AutomaticBackups.fileName("Home", "a", "2026-11-20-0900", sealed = false)
        val newestSelected = AutomaticBackups.fileName("Home", "a", "2026-11-24-0900", sealed = false)
        val otherBudget = AutomaticBackups.fileName("Home", "b", "2026-11-25-0900", sealed = false)
        val unscoped = "tandem-backup-home-2026-11-19-0900.zip"
        val names =
            listOf(
                olderSelected,
                newestSelected,
                otherBudget,
                unscoped,
                "tandem-backup-home-office-2026-11-25-0900.zip",
                "tandem-backup-home-2026-11-24-0900-copy.zip",
            )
        val delete = AutomaticBackups.toDelete(names, "a", keep = 1, written = newestSelected)
        assertEquals(listOf(olderSelected), delete)
        assertFalse(otherBudget in delete)
        assertFalse(unscoped in delete)
    }

    @Test
    fun sameShortNameBudgetsHaveSeparateBackupAndRetentionPatterns() {
        val firstOld = AutomaticBackups.fileName("Home", "budget-a", "2026-11-20-0900", sealed = false)
        val firstNew = AutomaticBackups.fileName("Home", "budget-a", "2026-11-24-0900", sealed = false)
        val secondOld = AutomaticBackups.fileName("Home", "budget-b", "2026-11-21-0900", sealed = false)
        val secondNew = AutomaticBackups.fileName("Home", "budget-b", "2026-11-25-0900", sealed = false)
        assertNotEquals(firstNew, secondNew)
        val names = listOf(firstOld, firstNew, secondOld, secondNew)

        assertEquals(listOf(firstOld), AutomaticBackups.toDelete(names, "budget-a", keep = 1, written = firstNew))
        assertEquals(listOf(secondOld), AutomaticBackups.toDelete(names, "budget-b", keep = 1, written = secondNew))
    }

    @Test
    fun givesLongNamesSharingAPrefixTheirOwnFiles() {
        val first = "Household budget for the whole family 2025 edition"
        val second = "Household budget for the whole family 2026 edition"
        val firstName = AutomaticBackups.fileName(first, "budget-a", "2026-11-24-0930", sealed = false)
        val secondName = AutomaticBackups.fileName(second, "budget-b", "2026-11-25-0930", sealed = false)
        assertEquals(firstName, AutomaticBackups.fileName(first, "budget-a", "2026-11-24-0930", sealed = false))
        val newer = AutomaticBackups.fileName(first, "budget-a", "2026-11-26-0930", sealed = false)
        val newerSecond = AutomaticBackups.fileName(second, "budget-b", "2026-11-26-0930", sealed = false)
        val names = listOf(firstName, secondName, newer, newerSecond)
        assertEquals(listOf(firstName), AutomaticBackups.toDelete(names, "budget-a", keep = 1, written = newer))
        assertEquals(listOf(secondName), AutomaticBackups.toDelete(names, "budget-b", keep = 1, written = newerSecond))
    }

    @Test
    fun trimsBackupsMadeUnderTheBudgetsOldNameByDate() {
        val oldest = AutomaticBackups.fileName("Home", "a", "2026-11-20-0900", sealed = false)
        val renamedOlder = AutomaticBackups.fileName("Zoo", "a", "2026-11-21-0900", sealed = false)
        val newest = AutomaticBackups.fileName("Apartment", "a", "2026-11-24-0900", sealed = true)
        val otherBudget = AutomaticBackups.fileName("Home", "b", "2026-11-19-0900", sealed = false)
        val names = listOf(newest, oldest, otherBudget, renamedOlder)
        assertEquals(listOf(renamedOlder, oldest), AutomaticBackups.toDelete(names, "a", keep = 1, written = newest))
    }

    @Test
    fun neverCountsPartialCopiesAndCleansThemUp() {
        fun backup(stamp: String) = AutomaticBackups.fileName("Home", "a", stamp, sealed = false)
        val names =
            listOf(
                backup("2026-11-20-0900"),
                backup("2026-11-22-0900"),
                backup("2026-11-26-0900") + ".partial",
                backup("2026-11-26-0910") + ".partial",
                "tandem-backup-home-office-2026-11-26-0900.zip.partial",
            )
        assertEquals(
            listOf(backup("2026-11-26-0900") + ".partial", backup("2026-11-26-0910") + ".partial"),
            AutomaticBackups.toDelete(names, "a", keep = 2, written = backup("2026-11-22-0900")),
        )
    }

    @Test
    fun neverDeletesTheBackupJustMadeWhenOthersAreDatedLater() {
        fun backup(stamp: String) = AutomaticBackups.fileName("Home", "a", stamp, sealed = false)
        val ahead = (1..7).map { backup("2027-11-0$it-0900") }
        val made = backup("2026-11-20-0900")
        assertEquals(emptyList(), AutomaticBackups.toDelete(ahead + made, "a", keep = 7, written = made))

        // Its own older ones are still trimmed, and the ones dated later stay.
        val older = backup("2026-11-19-0900")
        assertEquals(listOf(older), AutomaticBackups.toDelete(ahead + older + made, "a", keep = 1, written = made))
    }

    @Test
    fun savesUnderAPartialNameAndRemovesItWhenTheWriteFails(): Unit =
        runBlocking {
            val folder = mutableMapOf<String, ByteArray>()
            val rename: suspend (String, String) -> Unit = { from, to -> folder[to] = folder.remove(from)!! }
            val delete: suspend (String) -> Unit = { folder.remove(it) }
            AutomaticBackups.saveCompletely("b.zip", { folder[it] = byteArrayOf(1) }, rename, delete)
            assertEquals(setOf("b.zip"), folder.keys)
            assertFailsWith<IllegalStateException> {
                AutomaticBackups.saveCompletely(
                    "c.zip",
                    {
                        folder[it] = byteArrayOf(2)
                        error("disk full")
                    },
                    rename,
                    delete,
                )
            }
            assertFailsWith<IllegalStateException> {
                AutomaticBackups.saveCompletely("d.zip", { folder[it] = byteArrayOf(3) }, { _, _ -> error("rename failed") }, delete)
            }
            assertEquals(setOf("b.zip"), folder.keys)
        }

    @Test
    fun savesTheChoicesWithTheAppSettings() {
        val chosen =
            on.copy(
                intervalHours = 168,
                network = SyncNetwork.WIFI,
                keep = 14,
                folderLabel = "Documents",
                webDavUrl = "https://dav",
                webDavUser = "sam",
            )
        assertEquals(chosen, AutomaticBackupSettings.from(chosen.toPreferences()))
        assertEquals(AutomaticBackupSettings(), AutomaticBackupSettings.from(mapOf("autoBackupKeep" to "0", "autoBackupNetwork" to "x")))
        val state = AppState()
        state.automaticBackup = chosen
        val restored = AppState()
        restored.restorePersistentSettings(state.persistentSettings() + (AutomaticBackupSettings.LAST_RUN to "42"))
        assertEquals(chosen, restored.automaticBackup)
        assertEquals(42L, restored.automaticBackupLastRun)
    }

    private class FlakyStore(
        var value: String? = null,
        var broken: Boolean = false,
    ) : DeviceCredentialStore {
        override fun read(): String? = if (broken) error("keystore unavailable") else value

        override fun write(value: String) {
            if (broken) error("keystore unavailable")
            this.value = value
        }

        override fun clear() {
            if (broken) error("keystore unavailable")
            value = null
        }
    }

    @Test
    fun treatsAnUnreadablePassphraseAsSetAndReportsFailedSaves() {
        val store = FlakyStore()
        val secrets = BackupSecrets(store, FlakyStore())
        assertFalse(secrets.hasPassphrase())
        assertTrue(secrets.setPassphrase("secret"))
        assertTrue(secrets.hasPassphrase())
        store.broken = true
        assertTrue(secrets.hasPassphrase())
        assertFalse(secrets.setPassphrase(null))
        assertFalse(secrets.setPassphrase("other"))
        store.broken = false
        assertEquals("secret", store.value)
        assertTrue(secrets.setPassphrase(null))
        assertFalse(secrets.hasPassphrase())
    }

    @Test
    fun reportsAFailedWebDavPasswordSave() {
        val store = FlakyStore(broken = true)
        val secrets = BackupSecrets(FlakyStore(), store)
        assertFalse(secrets.setWebDavPassword("pw"))
        store.broken = false
        assertTrue(secrets.setWebDavPassword("pw"))
        assertEquals("pw", store.value)
    }

    @Test
    fun aMissingWebDavPasswordFailsTheUploadWithoutMovingTheLastBackup() =
        runBlocking {
            val queued = AutomaticBackupResult.deliver(toFolder = null, queueWebDav = {})
            assertEquals(setOf(BackupDestination.WEBDAV), queued.waiting)
            val made = queued.preferences(now = 42)
            assertNull(made[AutomaticBackupSettings.LAST_RUN])
            assertEquals("42", made[AutomaticBackupSettings.LAST_MADE])
            val result = queued.uploadFailed(BackupProblem.WEBDAV_PASSWORD)
            assertEquals(AutomaticBackupResult.failed(BackupProblem.WEBDAV_PASSWORD), result)
            val saved = result.preferences(now = 43)
            assertNull(saved[AutomaticBackupSettings.LAST_RUN])
            val state = AppState()
            state.automaticBackup = on.copy(folder = null, webDavUrl = "https://dav")
            state.restoreAutomaticBackupStatus(saved)
            assertNull(state.automaticBackupLastRun)
            assertEquals(
                uiText(Res.string.session_backup_summary_failed, uiText(Res.string.session_backup_problem_webdav_password)),
                automaticBackupSummary(state.automaticBackup, null, state.automaticBackupResult),
            )
        }

    @Test
    fun savesToTheFolderAtOnceAndSaysWhenWebDavIsWaitingForTheNetwork() =
        runBlocking {
            val settings = on.copy(webDavUrl = "https://dav")
            val result = AutomaticBackupResult.deliver(toFolder = {}, queueWebDav = {})
            assertEquals(setOf(BackupDestination.FOLDER), result.savedTo)
            assertEquals(setOf(BackupDestination.WEBDAV), result.waiting)
            val saved = result.preferences(now = 42)
            assertEquals("42", saved[AutomaticBackupSettings.LAST_RUN])
            assertEquals(result, AutomaticBackupResult.decode(saved[AutomaticBackupResult.KEY]))
            assertEquals(
                uiText(Res.string.session_backup_summary_folder_saved_webdav_waiting, uiText(Res.string.session_backup_waiting_for_wifi)),
                automaticBackupSummary(settings, "today", result),
            )
            assertEquals(
                uiText(
                    Res.string.session_backup_summary_folder_saved_webdav_waiting,
                    uiText(Res.string.session_backup_waiting_for_connection),
                ),
                automaticBackupSummary(settings.copy(network = SyncNetwork.ANY), "today", result),
            )
            val webDavOnly = AutomaticBackupResult.deliver(toFolder = null, queueWebDav = {})
            assertEquals(
                uiText(Res.string.session_backup_summary_webdav_waiting, uiText(Res.string.session_backup_waiting_for_wifi)),
                automaticBackupSummary(settings.copy(folder = null), null, webDavOnly),
            )

            val failed = result.uploadFailed(BackupProblem.WEBDAV)
            assertEquals(
                uiText(Res.string.session_backup_summary_folder_saved_webdav_failed),
                automaticBackupSummary(settings, "today", failed),
            )
            val uploaded = failed.uploaded()
            assertEquals(setOf(BackupDestination.FOLDER, BackupDestination.WEBDAV), uploaded.savedTo)
            assertEquals(uiText(Res.string.session_backup_summary_last_run, "today"), automaticBackupSummary(settings, "today", uploaded))
            assertEquals(
                uiText(Res.string.session_backup_summary_last_run_in, "today", "Documents"),
                automaticBackupSummary(settings.copy(folderLabel = "Documents"), "today", uploaded),
            )
            assertEquals(
                uiText(Res.string.session_backup_summary_last_run_in, "today", "dav.example.com"),
                automaticBackupSummary(
                    settings.copy(webDavUrl = "https://dav.example.com/backups"),
                    "today",
                    AutomaticBackupResult(AutomaticBackupResult.Outcome.SAVED, savedTo = setOf(BackupDestination.WEBDAV)),
                ),
            )
            assertEquals("43", uploaded.preferences(now = 43)[AutomaticBackupSettings.LAST_RUN])

            val lost = AutomaticBackupResult.deliver(toFolder = { error("permission revoked") }, queueWebDav = null)
            assertEquals(
                uiText(Res.string.session_backup_summary_failed, uiText(Res.string.session_backup_problem_folder)),
                automaticBackupSummary(on, "today", lost),
            )
            val lostFolder = AutomaticBackupResult.deliver(toFolder = { error("permission revoked") }, queueWebDav = {})
            assertEquals(
                uiText(Res.string.session_backup_summary_webdav_waiting_folder_failed, uiText(Res.string.session_backup_waiting_for_wifi)),
                automaticBackupSummary(settings, "today", lostFolder),
            )
        }

    @Test
    fun backsUpAStaleCopyAndSaysWhenItLastSynced() =
        runBlocking {
            assertNull(AutomaticBackups.staleSince(null, 100 * hour))
            assertNull(AutomaticBackups.staleSince(90 * hour, 100 * hour))
            assertEquals(70 * hour, AutomaticBackups.staleSince(70 * hour, 100 * hour))
            val result = AutomaticBackupResult.deliver(toFolder = {}, queueWebDav = null, budgetSyncedAt = 70 * hour)
            assertEquals(result, AutomaticBackupResult.decode(result.encode()))
            assertEquals(uiText(Res.string.session_backup_stale_note, "Nov 20"), staleBackupNote(result) { "Nov 20" })
            assertNull(staleBackupNote(result.copy(budgetSyncedAt = null)) { "Nov 20" })
            assertNull(staleBackupNote(AutomaticBackupResult.failed(BackupProblem.FOLDER).copy(budgetSyncedAt = 1)) { "Nov 20" })
            assertEquals(
                AutomaticBackupResult(AutomaticBackupResult.Outcome.SAVED, savedTo = setOf(BackupDestination.FOLDER)),
                AutomaticBackupResult.decode("SAVED;FOLDER;"),
            )
        }

    @Test
    fun recordsASkippedRunWithItsReason() {
        val skipped = AutomaticBackupResult.skipped(BackupProblem.SIGNED_OUT)
        val saved = skipped.preferences(now = 42)
        assertNull(saved[AutomaticBackupSettings.LAST_RUN])
        val restored = AppState()
        restored.restorePersistentSettings(on.toPreferences() + saved + (AutomaticBackupSettings.LAST_RUN to "7"))
        assertEquals(skipped, restored.automaticBackupResult)
        assertEquals(7L, restored.automaticBackupLastRun)
        assertEquals(
            uiText(Res.string.session_backup_summary_skipped, uiText(Res.string.session_backup_problem_signed_out)),
            automaticBackupSummary(on, "today", restored.automaticBackupResult),
        )
        assertNull(AutomaticBackupResult.decode("nonsense"))
    }

    @Test
    fun neverWritesAnEncryptedBudgetUnsealed() {
        assertTrue(AutomaticBackups.needsPassphrase(budgetEncrypted = true, hasPassphrase = false))
        assertFalse(AutomaticBackups.needsPassphrase(budgetEncrypted = true, hasPassphrase = true))
        assertFalse(AutomaticBackups.needsPassphrase(budgetEncrypted = false, hasPassphrase = false))
        assertFalse(AutomaticBackups.mayWrite(budgetEncrypted = true, sealed = false))
        assertTrue(AutomaticBackups.mayWrite(budgetEncrypted = true, sealed = true))
        assertTrue(AutomaticBackups.mayWrite(budgetEncrypted = false, sealed = false))
        val skipped = AutomaticBackupResult.skipped(BackupProblem.NEEDS_PASSPHRASE)
        assertEquals(skipped, AutomaticBackupResult.decode(skipped.encode()))
        assertNull(skipped.preferences(now = 42)[AutomaticBackupSettings.LAST_RUN])
        assertEquals(
            uiText(Res.string.session_backup_summary_skipped, uiText(Res.string.session_backup_problem_needs_passphrase)),
            automaticBackupSummary(on, "today", skipped),
        )
    }
}
