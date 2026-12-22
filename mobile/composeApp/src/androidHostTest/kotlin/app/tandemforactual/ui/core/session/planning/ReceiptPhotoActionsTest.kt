package app.tandemforactual.ui.core.session.planning

import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.planning.PlanningStore
import app.tandemforactual.data.planning.ReceiptPhotoSettings
import app.tandemforactual.data.planning.ReceiptPhotoUsage
import app.tandemforactual.data.planning.ReceiptPhotos
import app.tandemforactual.data.store.AlertKind
import app.tandemforactual.ui.MemoryCredentialStore
import app.tandemforactual.ui.core.session.PlanningKeyring
import app.tandemforactual.ui.core.session.ReceiptPhotoReminders
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.receiptPhotoRemovalMessage
import app.tandemforactual.ui.core.session.setReadOnlyMode
import app.tandemforactual.ui.newPlanningTestDatabase
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ReceiptPhotoActionsTest {
    @Test
    fun aTransactionIsFoundByItsIdThenTheTandemIdItWasAddedWith() {
        val earlierId = "tandem:00000000-0000-4000-8000-000000000001"
        assertEquals(listOf("actual-1", earlierId), receiptPhotoKeys("actual-1", earlierId))
        assertEquals(listOf("actual-1"), receiptPhotoKeys("actual-1", "bank-123"))
        assertEquals(listOf(earlierId), receiptPhotoKeys(earlierId, earlierId))
        assertEquals(listOf("actual-1"), receiptPhotoKeys("actual-1", "tandem:abc"))
        assertEquals(listOf("actual-1"), receiptPhotoKeys("actual-1", null))
        assertEquals(emptyList(), receiptPhotoKeys("", null))
    }

    @Test
    fun keepsReplacesAndRemovesAPhotoUnderTheKeyItWasSavedWith(): Unit =
        runBlocking {
            val database = newPlanningTestDatabase()
            try {
                val session = TandemMobileSession(TandemApiClient(), database, { 1_000L })
                val photo = ByteArray(40_000) { it.toByte() }
                assertTrue(session.saveReceiptPhoto("b1", listOf("tandem:abc"), photo))

                assertContentEquals(photo, session.loadReceiptPhoto("b1", listOf("actual-1", "tandem:abc")))
                assertTrue(session.saveReceiptPhoto("b1", listOf("actual-1", "tandem:abc"), byteArrayOf(1, 2)))
                assertEquals(setOf("tandem:abc"), session.receiptPhotoVersions("b1").first().keys)
                assertContentEquals(byteArrayOf(1, 2), session.loadReceiptPhoto("b1", listOf("tandem:abc")))
                assertNull(session.loadReceiptPhoto("b2", listOf("tandem:abc")))

                assertTrue(session.removeReceiptPhoto("b1", listOf("actual-1", "tandem:abc")))
                assertNull(session.loadReceiptPhoto("b1", listOf("tandem:abc")))
            } finally {
                database.close()
            }
        }

    @Test
    fun readOnlyBudgetsAndMissingStorageKeepPhotosAsTheyAre(): Unit =
        runBlocking {
            val database = newPlanningTestDatabase()
            try {
                val session = TandemMobileSession(TandemApiClient(), database, { 1_000L })
                assertTrue(session.saveReceiptPhoto("b1", listOf("t1"), byteArrayOf(1)))
                session.setReadOnlyMode(true)

                assertFalse(session.saveReceiptPhoto("b1", listOf("t1"), byteArrayOf(2)))
                assertFalse(session.removeReceiptPhoto("b1", listOf("t1")))
                session.setReadOnlyMode(false)
                assertFalse(session.saveReceiptPhoto("b1", emptyList(), byteArrayOf(2)))
                assertFalse(session.saveReceiptPhoto("", listOf("t1"), byteArrayOf(2)))
                assertFalse(session.saveReceiptPhoto("b1", listOf("t1"), ByteArray(0)))
                assertEquals(0, session.tidyReceiptPhotos("b1", readOnly = false).total)
                assertContentEquals(byteArrayOf(1), session.loadReceiptPhoto("b1", listOf("t1")))

                val offline = TandemMobileSession(TandemApiClient(), null, { 1_000L })
                assertFalse(offline.saveReceiptPhoto("b1", listOf("t1"), byteArrayOf(1)))
                assertFalse(offline.removeReceiptPhoto("b1", listOf("t1")))
                assertNull(offline.loadReceiptPhoto("b1", listOf("t1")))
                assertEquals(emptyList(), offline.receiptPhotoVersions("b1").toList())
                assertEquals(0, offline.tidyReceiptPhotos("b1", readOnly = false).total)
            } finally {
                database.close()
            }
        }

    @Test
    fun settingsRemoveOldPhotosAndKeepWithinTheLimit(): Unit =
        runBlocking {
            val database = newPlanningTestDatabase()
            try {
                var now = 1_000L
                val session = TandemMobileSession(TandemApiClient(), database, { now })
                assertEquals(ReceiptPhotoSettings(), session.receiptPhotoSettings("b1").first())
                assertTrue(session.saveReceiptPhotoSettings("b1", ReceiptPhotoSettings(keep = true, keepMonths = 3, limitMegabytes = 1)))
                session.saveReceiptPhoto("b1", listOf("old"), ByteArray(400_000))
                now = 2_000
                session.saveReceiptPhoto("b1", listOf("mid"), ByteArray(400_000))
                now = 3_000
                session.saveReceiptPhoto("b1", listOf("new"), ByteArray(400_000))
                assertEquals(setOf("mid", "new"), session.receiptPhotoVersions("b1").first().keys)
                assertEquals(ReceiptPhotoUsage(2, 800_000), session.receiptPhotoUsage("b1").first())

                now += 4 * 2_629_800_000L
                assertEquals(ReceiptPhotoRemoval(byAge = 2, bySize = 0), session.tidyReceiptPhotos("b1", readOnly = false))
                assertEquals(ReceiptPhotoUsage(0, 0), session.receiptPhotoUsage("b1").first())

                session.saveReceiptPhoto("b1", listOf("t1"), byteArrayOf(1))
                assertEquals(0, session.tidyReceiptPhotos("b1", readOnly = true).total)
                session.setReadOnlyMode(true)
                assertFalse(session.saveReceiptPhotoSettings("b1", ReceiptPhotoSettings()))
                assertNull(session.deleteAllReceiptPhotos("b1"))
                session.setReadOnlyMode(false)
                assertEquals(1, session.deleteAllReceiptPhotos("b1"))
                assertTrue(session.saveReceiptPhotoSettings("b1", ReceiptPhotoSettings(keepMonths = 0, limitMegabytes = 0)))

                val offline = TandemMobileSession(TandemApiClient(), null, { now })
                assertEquals(ReceiptPhotoSettings(), offline.receiptPhotoSettings("b1").first())
                assertEquals(ReceiptPhotoUsage(0, 0), offline.receiptPhotoUsage("b1").first())
                assertFalse(offline.saveReceiptPhotoSettings("b1", ReceiptPhotoSettings()))
                assertNull(offline.deleteAllReceiptPhotos("b1"))
            } finally {
                database.close()
            }
        }

    @Test
    fun backgroundSyncRemovesOldPhotosAndSaysHowMany(): Unit =
        runBlocking {
            val database = newPlanningTestDatabase()
            try {
                val keys = MemoryCredentialStore()
                assertNull(ReceiptPhotoReminders.alert(database, database, keys, "b1", 1_000))
                val keyring = PlanningKeyring(keys)
                val photos = ReceiptPhotos(PlanningStore(database.planningRecordDao(), "b1", keyring.cipherFor("b1")) { 1_000 }, { 1_000 })
                photos.save(ReceiptPhotoSettings(keep = true, keepMonths = 3))
                photos.save("t1", byteArrayOf(1))
                photos.save("t2", byteArrayOf(2))
                assertNull(ReceiptPhotoReminders.alert(database, database, keys, "b1", 2_000))

                val alert = ReceiptPhotoReminders.alert(database, database, keys, "b1", 4 * 2_629_800_000L)
                assertEquals(AlertKind.RECEIPT_PHOTOS, alert?.kind)
                assertTrue(alert?.message.orEmpty().startsWith("Deleted 2 old receipt photos"))
                assertEquals(emptyMap(), photos.attached().first())
                assertNull(receiptPhotoRemovalMessage(ReceiptPhotoRemoval(0, 0)))
            } finally {
                database.close()
            }
        }
}
