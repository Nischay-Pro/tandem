package app.tandemforactual.ui.core.session.planning

import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.planning.PlanningStore
import app.tandemforactual.data.planning.ReceiptPhotoSettings
import app.tandemforactual.data.planning.ReceiptPhotoUsage
import app.tandemforactual.data.planning.ReceiptPhotos
import app.tandemforactual.data.store.AlertKind
import app.tandemforactual.data.store.AppPreferencesStore
import app.tandemforactual.ui.MemoryCredentialStore
import app.tandemforactual.ui.core.session.PlanningKeyring
import app.tandemforactual.ui.core.session.ReceiptPhotoReminders
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.receiptPhotoOrphans
import app.tandemforactual.ui.core.session.receiptPhotoRemovalAllowed
import app.tandemforactual.ui.core.session.receiptPhotoRemovalKey
import app.tandemforactual.ui.core.session.receiptPhotoRemovalMessage
import app.tandemforactual.ui.core.session.saveReceiptPhotoOrphans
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
                // As someone who already said yes to removal on this device.
                session.preferencesStore?.putValue(receiptPhotoRemovalKey("b1"), "true")
                session.saveReceiptPhoto("b1", listOf("old"), ByteArray(400_000))
                now = 2_000
                session.saveReceiptPhoto("b1", listOf("mid"), ByteArray(400_000))
                now = 3_000
                session.saveReceiptPhoto("b1", listOf("new"), ByteArray(400_000))
                assertTrue(session.removeWaitingReceiptPhotos("b1", setOf("old")))
                assertEquals(setOf("mid", "new"), session.receiptPhotoVersions("b1").first().keys)
                assertEquals(ReceiptPhotoUsage(2, 800_000), session.receiptPhotoUsage("b1").first())

                now += 4 * 2_629_800_000L
                // Both at once is unusual, so it asks again before removing them.
                assertEquals(0, session.tidyReceiptPhotos("b1", readOnly = false).total)
                val due = checkNotNull(session.receiptPhotosWaiting("b1").first())
                assertEquals(setOf("mid", "new"), due.byAge)
                assertTrue(session.removeWaitingReceiptPhotos("b1", due.keys))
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
    fun backgroundSyncRemovesOldPhotosOnlyOnceAllowedAndSaysHowMany(): Unit =
        runBlocking {
            val database = newPlanningTestDatabase()
            try {
                val keys = MemoryCredentialStore()
                assertNull(ReceiptPhotoReminders.alert(database, database, keys, "b1", 1_000))
                val keyring = PlanningKeyring(keys)
                var added = 1_000L
                val photos = ReceiptPhotos(PlanningStore(database.planningRecordDao(), "b1", keyring.cipherFor("b1")) { added }, { added })
                photos.save(ReceiptPhotoSettings(keep = true, keepMonths = 3))
                photos.save("t1", byteArrayOf(1))
                photos.save("t2", byteArrayOf(2))
                added = 4 * MONTH
                (3..10).forEach { photos.save("t$it", byteArrayOf(3)) }
                val later = 4 * MONTH + 1_000

                assertNull(ReceiptPhotoReminders.alert(database, database, keys, "b1", later))
                assertEquals(10, photos.attached().first().size)

                AppPreferencesStore(database).putValue(receiptPhotoRemovalKey("b1"), "true")
                val alert = ReceiptPhotoReminders.alert(database, database, keys, "b1", later)
                assertEquals(AlertKind.RECEIPT_PHOTOS, alert?.kind)
                assertTrue(alert?.message.orEmpty().startsWith("Deleted 2 old receipt photos"))

                // A clock a year ahead makes every photo look old, which is never removed without asking.
                assertNull(ReceiptPhotoReminders.alert(database, database, keys, "b1", later + 12 * MONTH))
                assertEquals(8, photos.attached().first().size)
                assertNull(receiptPhotoRemovalMessage(ReceiptPhotoRemoval(0, 0)))
            } finally {
                database.close()
            }
        }

    @Test
    fun settingsSavedByAnEarlierVersionRemoveNothingUntilAnswered(): Unit =
        runBlocking {
            val database = newPlanningTestDatabase()
            try {
                var now = 1_000L
                val session = TandemMobileSession(TandemApiClient(), database, { now })
                // What an earlier version saved on turning photos on: its defaults, written out.
                assertTrue(session.saveReceiptPhotoSettings("b1", ReceiptPhotoSettings(keep = true, keepMonths = 12, limitMegabytes = 250)))
                session.saveReceiptPhoto("b1", listOf("t1"), byteArrayOf(1))
                assertNull(session.receiptPhotosWaiting("b1").first())
                now += 13 * MONTH

                assertEquals(0, session.tidyReceiptPhotos("b1", readOnly = false).total)
                assertEquals(setOf("t1"), session.receiptPhotosWaiting("b1").first()?.byAge)
                session.setReadOnlyMode(true)
                assertFalse(session.removeWaitingReceiptPhotos("b1", setOf("t1")))
                session.setReadOnlyMode(false)
                // Only what was shown goes.
                assertTrue(session.removeWaitingReceiptPhotos("b1", emptySet()))
                assertEquals(setOf("t1"), session.receiptPhotoVersions("b1").first().keys)

                assertTrue(session.keepAllReceiptPhotos("b1"))
                val kept = session.receiptPhotoSettings("b1").first()
                assertEquals(0 to 0, kept.keepMonths to kept.limitMegabytes)
                assertNull(session.receiptPhotosWaiting("b1").first())
                assertEquals(setOf("t1"), session.receiptPhotoVersions("b1").first().keys)
                // Turning a limit on again asks again.
                assertTrue(session.saveReceiptPhotoSettings("b1", kept.copy(keepMonths = 3)))
                assertEquals(setOf("t1"), session.receiptPhotosWaiting("b1").first()?.byAge)

                val offline = TandemMobileSession(TandemApiClient(), null, { now })
                assertNull(offline.receiptPhotosWaiting("b1").first())
                assertFalse(offline.removeWaitingReceiptPhotos("b1", setOf("t1")))
            } finally {
                database.close()
            }
        }

    @Test
    fun keepAllLeavesLocalConsentAndLimitsUntouchedInReadOnlyMode(): Unit =
        runBlocking {
            val database = newPlanningTestDatabase()
            try {
                val session = TandemMobileSession(TandemApiClient(), database, { 1_000L })
                val store = checkNotNull(session.preferencesStore)
                assertTrue(session.saveReceiptPhotoSettings("b1", ReceiptPhotoSettings(keep = true, keepMonths = 12, limitMegabytes = 250)))
                store.putValue(receiptPhotoRemovalKey("b1"), "true")
                session.setReadOnlyMode(true)

                assertFalse(session.keepAllReceiptPhotos("b1"))
                assertTrue(store.receiptPhotoRemovalAllowed("b1"))
                assertEquals(12 to 250, session.receiptPhotoSettings("b1").first().let { it.keepMonths to it.limitMegabytes })

                val offline = TandemMobileSession(TandemApiClient(), null, { 1_000L })
                assertFalse(offline.keepAllReceiptPhotos("b1"))

                session.setReadOnlyMode(false)
                assertTrue(session.keepAllReceiptPhotos("b1"))
                assertFalse(store.receiptPhotoRemovalAllowed("b1"))
                assertEquals(0 to 0, session.receiptPhotoSettings("b1").first().let { it.keepMonths to it.limitMegabytes })
            } finally {
                database.close()
            }
        }

    @Test
    fun whenThisDeviceFirstSawEachDeletionIsKeptHere(): Unit =
        runBlocking {
            val database = newPlanningTestDatabase()
            try {
                val store = AppPreferencesStore(database)
                assertEquals(emptyMap(), store.receiptPhotoOrphans("b1"))
                store.saveReceiptPhotoOrphans("b1", mapOf("t1" to 5L))
                assertEquals(mapOf("t1" to 5L), store.receiptPhotoOrphans("b1"))
                assertEquals(emptyMap(), store.receiptPhotoOrphans("b2"))
            } finally {
                database.close()
            }
        }
}

private const val MONTH = 2_629_800_000L
