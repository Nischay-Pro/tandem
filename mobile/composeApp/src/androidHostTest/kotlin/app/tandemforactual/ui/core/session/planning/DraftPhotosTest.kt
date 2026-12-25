package app.tandemforactual.ui.core.session.planning

import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.planning.PlanningStore
import app.tandemforactual.data.store.clearAllLocalData
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.whileOpen
import app.tandemforactual.ui.newPlanningTestDatabase
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DraftPhotosTest {
    private val photo = ByteArray(40_000) { it.toByte() }

    private fun withSession(
        clock: () -> Long = { 1_000L },
        block: suspend (TandemMobileSession, PlanningStore) -> Unit,
    ): Unit =
        runBlocking {
            val database = newPlanningTestDatabase()
            try {
                val session = TandemMobileSession(TandemApiClient(), database, clock)
                session.whileOpen { block(session, checkNotNull(session.planning.planningStore("b1"))) }
            } finally {
                database.close()
            }
        }

    @Test
    fun aDraftPhotoComesBackByItsIdAndNothingReachesThePlanningStore() =
        withSession { session, planning ->
            assertTrue(session.saveDraftPhoto("b1", "draft-1", photo))

            assertContentEquals(photo, session.loadDraftPhoto("b1", "draft-1"))
            assertNull(session.loadDraftPhoto("b1", "draft-2"))
            assertNull(session.loadDraftPhoto("b2", "draft-1"))
            assertEquals(emptyList(), planning.backupRecords())
            assertEquals(emptyMap(), session.receiptPhotoVersions("b1").first())
            assertNull(session.loadReceiptPhoto("b1", listOf("draft-1")))
        }

    @Test
    fun removingTheDraftPhotoLeavesNothing() =
        withSession { session, _ ->
            session.saveDraftPhoto("b1", "draft-1", photo)

            session.removeDraftPhoto("b1", "draft-1")

            assertNull(session.loadDraftPhoto("b1", "draft-1"))
        }

    @Test
    fun savingKeepsThePhotoWithTheEntryAndTheDraftCopyGoesOnlyOnceItIsThere() =
        withSession { session, _ ->
            session.saveDraftPhoto("b1", "draft-1", photo)

            assertTrue(session.saveReceiptPhoto("b1", listOf("draft-1"), photo))
            session.removeDraftPhoto("b1", "draft-1")

            assertNull(session.loadDraftPhoto("b1", "draft-1"))
            assertContentEquals(photo, session.loadReceiptPhoto("b1", listOf("draft-1")))
        }

    @Test
    fun theSweepDropsEveryDraftPhotoButTheLiveDrafts() =
        withSession { session, _ ->
            session.saveDraftPhoto("b1", "old", photo)
            session.saveDraftPhoto("b1", "live", photo)
            session.saveDraftPhoto("b2", "live", photo)

            session.sweepDraftPhotos("b1", "live")

            assertNull(session.loadDraftPhoto("b1", "old"))
            assertNull(session.loadDraftPhoto("b2", "live"))
            assertContentEquals(photo, session.loadDraftPhoto("b1", "live"))
        }

    @Test
    fun signingOutOrErasingTheLocalDataRemovesEveryDraftPhoto() =
        withSession { session, _ ->
            session.saveDraftPhoto("b1", "draft-1", photo)
            session.saveDraftPhoto("b2", "draft-2", photo)

            checkNotNull(session.mainStorage).repository.clearAllLocalData()

            assertNull(session.loadDraftPhoto("b1", "draft-1"))
            assertNull(session.loadDraftPhoto("b2", "draft-2"))
        }

    @Test
    fun anEncryptedBudgetThatIsNotOpenHasNowhereToKeepAPhotoAndTheMainDatabaseStaysEmpty() =
        withSession { session, _ ->
            session.encryptedStorageRequired = setOf("b-encrypted")

            assertFalse(session.saveDraftPhoto("b-encrypted", "draft-1", photo))

            assertNull(session.loadDraftPhoto("b-encrypted", "draft-1"))
            assertNull(checkNotNull(session.mainStorage).database.draftPhotoDao().find("b-encrypted", "draft-1"))
        }
}
