package app.tandemforactual.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import app.tandemforactual.api.client.RestoredBudget
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.planning.OpenedBackup
import app.tandemforactual.data.planning.PickedBackup
import app.tandemforactual.data.store.AppPreferencesStore
import app.tandemforactual.data.store.noteBudgetErasure
import app.tandemforactual.ui.core.RESTORE_UNFINISHED_KEY
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.formatInteger
import app.tandemforactual.ui.core.format.pluralUiText
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.platform.CopyingBackup
import app.tandemforactual.ui.core.session.BackupSecrets
import app.tandemforactual.ui.core.session.RestoreProgress
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.bindEncryptedBudgetDatabase
import app.tandemforactual.ui.core.session.notingRestore
import app.tandemforactual.ui.core.session.reportUnfinishedRestore
import app.tandemforactual.ui.core.session.signOutAndClearLocalData
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.feature.export.BackupCopyingRow
import app.tandemforactual.ui.feature.export.BackupEncryption
import app.tandemforactual.ui.feature.export.BackupFlow
import app.tandemforactual.ui.feature.export.RestoreRun
import app.tandemforactual.ui.feature.export.RestoreTarget
import app.tandemforactual.ui.feature.export.RestoringRow
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.backup_nothing_restored
import app.tandemforactual.ui.generated.resources.backup_restore_unfinished
import app.tandemforactual.ui.generated.resources.backup_restored_extras
import kotlin.io.path.createTempFile
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

private const val BACKUP =
    """{"format":"tandem-planning-backup","version":1,"budgetId":"b1","budgetName":"Home","createdOn":"2026-11-20",""" +
        """"records":[{"id":"g1","type":"planning.savings_goal","body":{"name":"Holiday"}},""" +
        """{"id":"g2","type":"planning.savings_goal","body":{"name":"New car"}}]}"""

@RunWith(RobolectricTestRunner::class)
class RestoreOutlivesItsPageTest {
    @get:Rule(order = 0)
    val databases = TestDatabases()

    @get:Rule(order = 1)
    val composeTestRule = createComposeRule()

    private val database: TandemDatabase = databases.open()
    private val session = databases.track(TandemMobileSession(TandemApiClient(), database, { 100L }))
    private val state =
        AppState().apply {
            selectedBudgetId = "b1"
            selectedBudget = "Home"
        }

    private fun notices() = session.transactions.undoNotices.map { it.message to it.kind }

    @Test
    fun choosingTheOtherWayToRestoreDropsTheLastOnesError() =
        runBlocking {
            coroutineScope {
                val encryption = BackupEncryption(BackupSecrets(MemoryCredentialStore(), MemoryCredentialStore()), false)
                val flow = BackupFlow(state, session, this, encryption, { _, _, _ -> }, {}, lasting = this)
                val file = createTempFile(suffix = ".backup").toFile().apply { writeText(BACKUP) }
                flow.onPicked(PickedBackup.Copied(file.path))
                while (flow.opening) delay(5)
                state.lockEditing = true
                flow.confirmRestore()

                flow.restoreTarget = flow.restoreTarget
                assertNotNull(flow.restoreError)

                flow.restoreTarget = RestoreTarget.NEW_BUDGET
                assertNull(flow.restoreError)
                flow.cancelRestore()
            }
        }

    @Test
    fun aRestoreWhosePageWasLeftFinishesAndSaysSoWhereverThePersonIs() =
        runBlocking {
            val reports = mutableListOf<Pair<UiText, InlineMessageKind>>()
            coroutineScope {
                val encryption = BackupEncryption(BackupSecrets(MemoryCredentialStore(), MemoryCredentialStore()), false)
                val flow = BackupFlow(state, session, this, encryption, { _, _, _ -> }, { reports += it }, lasting = this)
                val file = createTempFile(suffix = ".backup").toFile().apply { writeText(BACKUP) }
                flow.onPicked(PickedBackup.Copied(file.path))
                while (flow.opening) delay(5)

                flow.confirmRestore()
                flow.restores.leave(uploading = false)
            }

            val expected = pluralUiText(Res.plurals.backup_restored_extras, 2, formatInteger(2))
            assertEquals(listOf(expected to InlineMessageKind.SUCCESS), notices())
            assertTrue(reports.isEmpty())
            assertNull(session.pickedBackup.restoring)
            assertNull(AppPreferencesStore(database).read()[RESTORE_UNFINISHED_KEY])
        }

    @Test
    fun aRestoreTheAppWasStoppedInIsReportedAtEveryStartUntilItsMessageIsClosed() =
        runBlocking {
            AppPreferencesStore(database).putValue(RESTORE_UNFINISHED_KEY, "true")

            // Settings saved since, as a restored budget's catalog is, keep the note.
            AppPreferencesStore(database).save(mapOf("selectedBudgetId" to "b1"))
            session.reportUnfinishedRestore()
            session.reportUnfinishedRestore()

            assertEquals(listOf(uiText(Res.string.backup_restore_unfinished) to InlineMessageKind.WARNING), notices())
            repeat(5) { session.transactions.showNotice(uiText(Res.string.backup_nothing_restored), "b1", InlineMessageKind.INFO) }
            val message = session.transactions.undoNotices.single { it.message == uiText(Res.string.backup_restore_unfinished) }

            // Stopped again before it was closed.
            val next = databases.track(TandemMobileSession(TandemApiClient(), database, { 100L }))
            next.reportUnfinishedRestore()
            assertEquals(1, next.transactions.undoNotices.size)

            next.transactions.undoNotices
                .single()
                .onClose
                ?.invoke()
            assertNull(AppPreferencesStore(database).read()[RESTORE_UNFINISHED_KEY])
            assertNotNull(message.onClose)
            Unit
        }

    @Test
    fun signingOutClosesTheRestoreMessages() =
        runBlocking {
            session.transactions.showNotice(uiText(Res.string.backup_restore_unfinished), "", InlineMessageKind.WARNING) {}

            assertTrue(session.signOutAndClearLocalData())

            assertTrue(notices().isEmpty())
        }

    @Test
    fun anEarlierUnfinishedRestoreIsKeptThroughAFailedOneAndClearedByARepeatedOne() =
        runBlocking {
            val store = AppPreferencesStore(database)
            store.putValue(RESTORE_UNFINISHED_KEY, "true")
            session.reportUnfinishedRestore()

            session.notingRestore {}
            assertNotNull(store.read()[RESTORE_UNFINISHED_KEY])
            assertEquals(1, notices().size)

            coroutineScope {
                val goals = listOf(Triple("Holiday", "planning.savings_goal", buildJsonObject { put("name", "Holiday") }))
                val restores = RestoreRun(state, session, session.pickedBackup, this) {}
                restores.start(goals.size, stoppable = false) {
                    restores.extrasOnly("b1", OpenedBackup.Contents(null, null, goals, "b1", "Home", null, null), 0)
                }
            }

            assertNull(store.read()[RESTORE_UNFINISHED_KEY])
            assertTrue(notices().isEmpty())
        }

    @Test
    fun aRestoreStillRunningIsNotReportedAsUnfinished() =
        runBlocking {
            AppPreferencesStore(database).putValue(RESTORE_UNFINISHED_KEY, "true")
            session.pickedBackup.restoring = RestoreProgress(1, 2)

            session.reportUnfinishedRestore()

            assertTrue(notices().isEmpty())
            assertNotNull(AppPreferencesStore(database).read()[RESTORE_UNFINISHED_KEY])
            Unit
        }

    @Test
    fun comingBackDuringARestoreShowsItRunningInsteadOfAskingAgain() =
        runBlocking {
            val file = createTempFile(suffix = ".backup").toFile().apply { writeText(BACKUP) }
            session.pickedBackup.path = file.path
            session.pickedBackup.restoring = RestoreProgress(0, 0)

            coroutineScope {
                val encryption = BackupEncryption(BackupSecrets(MemoryCredentialStore(), MemoryCredentialStore()), false)
                val flow = BackupFlow(state, session, this, encryption, { _, _, _ -> }, {}, lasting = this)

                flow.resume()

                assertFalse(flow.opening)
                assertNull(flow.pendingRestore)
            }
            assertTrue(file.exists())
        }

    @Test
    fun theExtrasOfANewBudgetStayItsOwnThoughAnEncryptedOneIsOpenedDuringTheUpload() =
        runBlocking {
            val vault = databases.open()

            restoreAsNewBudget { session.bindEncryptedBudgetDatabase("encrypted-budget", vault) }

            assertEquals(2, database.planningRecordDao().all("restored").size)
            assertTrue(vault.planningRecordDao().all("restored").isEmpty())
        }

    @Test
    fun anEraseDuringTheUploadLeavesNothingToBeWrittenBack() =
        runBlocking {
            restoreAsNewBudget { noteBudgetErasure() }

            assertTrue(database.planningRecordDao().all("restored").isEmpty())
            assertNull(session.pickedBackup.restoring)
        }

    private suspend fun restoreAsNewBudget(duringTheUpload: suspend () -> Unit) =
        coroutineScope {
            val uploading = CompletableDeferred<Unit>()
            val upload = CompletableDeferred<Unit>()
            val restores = RestoreRun(state, session, session.pickedBackup, this) {}
            val goals = listOf("Holiday", "New car").map { Triple(it, "planning.savings_goal", buildJsonObject { put("name", it) }) }
            val backup = OpenedBackup.Contents(null, null, goals, "b1", "Home", null, null)
            restores.start(goals.size, stoppable = false) {
                uploading.complete(Unit)
                upload.await()
                restores.intoNewBudget(RestoredBudget("restored", "Home", false), backup, "", 0)
            }
            uploading.await()
            duringTheUpload()
            upload.complete(Unit)
        }

    @Test
    fun theScreenShowsHowFarARestoreGot() {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                Column {
                    RestoringRow(RestoreProgress(3, 400))
                    BackupCopyingRow(CopyingBackup(10L shl 20).apply { copied = 5L shl 20 }) {}
                }
            }
        }

        composeTestRule.onNodeWithText("Restoring backup").assertExists()
        composeTestRule.onNodeWithText("3 of 400").assertExists()
        composeTestRule.onNodeWithText("MB of ", substring = true).assertExists()
    }
}
