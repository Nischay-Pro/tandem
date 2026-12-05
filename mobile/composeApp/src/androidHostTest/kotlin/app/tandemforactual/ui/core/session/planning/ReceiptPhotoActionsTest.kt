package app.tandemforactual.ui.core.session.planning

import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.ui.core.session.TandemMobileSession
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
        assertEquals(listOf("actual-1", "tandem:abc"), receiptPhotoKeys("actual-1", "tandem:abc"))
        assertEquals(listOf("actual-1"), receiptPhotoKeys("actual-1", "bank-123"))
        assertEquals(listOf("tandem:abc"), receiptPhotoKeys("tandem:abc", "tandem:abc"))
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
                session.removeOrphanReceiptPhotos("b1")
                assertContentEquals(byteArrayOf(1), session.loadReceiptPhoto("b1", listOf("t1")))

                val offline = TandemMobileSession(TandemApiClient(), null, { 1_000L })
                assertFalse(offline.saveReceiptPhoto("b1", listOf("t1"), byteArrayOf(1)))
                assertFalse(offline.removeReceiptPhoto("b1", listOf("t1")))
                assertNull(offline.loadReceiptPhoto("b1", listOf("t1")))
                assertEquals(emptyList(), offline.receiptPhotoVersions("b1").toList())
                offline.removeOrphanReceiptPhotos("b1")
            } finally {
                database.close()
            }
        }
}
