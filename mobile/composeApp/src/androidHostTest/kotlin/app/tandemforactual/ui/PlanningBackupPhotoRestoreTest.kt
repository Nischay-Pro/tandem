package app.tandemforactual.ui

import app.tandemforactual.api.client.RestoredBudget
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.api.client.TandemApiException
import app.tandemforactual.data.planning.BackupIntake
import app.tandemforactual.data.planning.BackupPhoto
import app.tandemforactual.data.planning.BudgetBackupFile
import app.tandemforactual.data.planning.ReceiptPhotos
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.formatInteger
import app.tandemforactual.ui.core.format.load
import app.tandemforactual.ui.core.format.pluralUiText
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.PlanningBackupSource
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.planningBackupJson
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.feature.export.RestoreTarget
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.backup_photos_not_restored
import app.tandemforactual.ui.generated.resources.backup_restored_as_new
import app.tandemforactual.ui.generated.resources.backup_restored_extras
import app.tandemforactual.ui.generated.resources.backup_two_sentences
import java.io.File
import kotlin.io.path.createTempFile
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

private val RECEIPT = ByteArray(2_000) { (it % 251).toByte() }

@RunWith(RobolectricTestRunner::class)
internal class PlanningBackupPhotoRestoreTest : PlanningBackupFlowTest() {
    @Test
    fun aHostileRecordNamesNoFileAndAFailedRestoreLeavesNoUnpackedPhoto(): Unit =
        runBlocking {
            val database = newPlanningTestDatabase()
            val victim = createTempFile(suffix = ".victim").toFile().apply { writeText("keep me!") }
            val scratch = File(BackupIntake.temporaryDirectory)

            fun unpackedPhotos() = scratch.list().orEmpty().filter { "photo" in it }
            try {
                val reports = mutableListOf<Pair<UiText, InlineMessageKind>>()
                val session = TandemMobileSession(TandemApiClient(), database, { 100L })
                var unpackedBeforeTheUpload = 0
                val failing =
                    flow(session, this, reports) { _, _, _, _ ->
                        unpackedBeforeTheUpload = unpackedPhotos().size
                        throw TandemApiException("sign_in_expired")
                    }
                failing.onPicked(backupWithAPhoto())
                failing.settle()
                failing.confirmRestore()
                failing.settle()
                assertEquals(1, unpackedBeforeTheUpload)
                assertEquals(emptyList(), unpackedPhotos())

                val hostile =
                    planningBackupJson(
                        listOf(Triple("g", "planning.savings_goal", buildJsonObject { put("file", victim.path) })),
                        PlanningBackupSource("b1", "Home", "2026-12-31"),
                    )
                val flow = flow(session, this, reports) { _, _, name, _ -> RestoredBudget("b9", name, encrypted = false) }
                flow.openBudget = {}
                flow.onPicked(backupBytes(TEST_DATABASE, """{"id":"b1"}""", hostile, null))
                flow.settle()
                flow.confirmRestore()
                flow.settle()
                assertEquals("keep me!", victim.readText())
            } finally {
                database.close()
                victim.delete()
            }
        }

    /** A backup holding one transaction's photo, and the record of a second whose photo isn't in it. */
    private fun backupWithAPhoto(): ByteArray {
        fun record(id: String) =
            Triple(
                id,
                ReceiptPhotos.TYPE,
                buildJsonObject {
                    put("version", "v")
                    put("parts", 1)
                    put("size", RECEIPT.size)
                    put("addedAt", 1)
                },
            )
        val planning =
            planningBackupJson(listOf(record("kept"), record("lost")), PlanningBackupSource("b1", "Home", "2026-12-31"))
        val photos = listOf(BackupPhoto("kept", RECEIPT.size, 1L) { RECEIPT })
        return runBlocking { BudgetBackupFile.build(TEST_DATABASE, """{"id":"b1"}""", planning, null, photos)!!.bytes }
    }

    private suspend fun assertPhotoShown(
        session: TandemMobileSession,
        budgetId: String,
    ) {
        val photos = ReceiptPhotos(assertNotNull(session.planning.planningStore(budgetId)), { 2L })
        assertEquals(setOf("kept"), photos.attached().first().keys)
        assertTrue(RECEIPT.contentEquals(photos.load("kept")))
    }

    private val oneNotRestored = pluralUiText(Res.plurals.backup_photos_not_restored, 1, formatInteger(1))

    @Test
    fun aRestoreAsNewBudgetBringsItsPhotosAndSaysWhatIsMissing(): Unit =
        runBlocking {
            val database = newPlanningTestDatabase()
            try {
                val reports = mutableListOf<Pair<UiText, InlineMessageKind>>()
                val session = TandemMobileSession(TandemApiClient(), database, { 100L })
                val flow =
                    flow(session, this, reports) { _, _, name, _ -> RestoredBudget("b9", name, encrypted = false) }
                flow.openBudget = {}
                flow.onPicked(backupWithAPhoto())
                flow.settle()
                flow.confirmRestore()
                flow.settle()

                assertPhotoShown(session, "b9")
                val notice = session.transactions.undoNotices.single()
                val done = uiText(Res.string.backup_restored_as_new, "Home (restored)")
                assertEquals(
                    uiText(Res.string.backup_two_sentences, done, oneNotRestored) to InlineMessageKind.WARNING,
                    notice.message to notice.kind,
                )
            } finally {
                database.close()
            }
        }

    @Test
    fun restoringOnlyTheExtrasBringsTheirPhotosAndSaysWhatIsMissing(): Unit =
        runBlocking {
            val database = newPlanningTestDatabase()
            try {
                val reports = mutableListOf<Pair<UiText, InlineMessageKind>>()
                val session = TandemMobileSession(TandemApiClient(), database, { 100L })
                val flow = flow(session, this, reports)
                flow.onPicked(backupWithAPhoto())
                flow.settle()
                flow.restoreTarget = RestoreTarget.EXTRAS_ONLY
                flow.confirmRestore()
                // Restoring the extras alone shows its progress on the held backup, not on the flow.
                while (session.pickedBackup.restoring != null) delay(5)

                assertPhotoShown(session, "b1")
                val done = pluralUiText(Res.plurals.backup_restored_extras, 1, formatInteger(1))
                val shown = session.transactions.undoNotices.map { it.message to it.kind } + reports
                assertEquals(
                    listOf(uiText(Res.string.backup_two_sentences, done, oneNotRestored) to InlineMessageKind.WARNING),
                    shown,
                )
            } finally {
                database.close()
            }
        }
}
