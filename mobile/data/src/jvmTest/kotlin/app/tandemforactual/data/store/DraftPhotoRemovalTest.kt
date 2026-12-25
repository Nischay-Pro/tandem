package app.tandemforactual.data.store

import app.tandemforactual.data.database.DraftPhotoEntity
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlinx.coroutines.runBlocking

/** A receipt photo of an unsaved transaction goes with its budget, and with everything when all local data goes. */
class DraftPhotoRemovalTest : LocalBudgetRepositoryFixtures() {
    private val receipt = byteArrayOf(1, 2, 3)

    @Test
    fun removingABudgetRemovesOnlyItsPhotos() =
        runBlocking<Unit> {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 100L }
                val photos = database.draftPhotoDao()
                photos.put(DraftPhotoEntity(BUDGET, "draft-1", 1L, receipt))
                photos.put(DraftPhotoEntity("other-budget", "draft-2", 2L, receipt))

                repository.removeBudget(BUDGET)

                assertNull(photos.find(BUDGET, "draft-1"))
                assertNotNull(photos.find("other-budget", "draft-2"))
            } finally {
                database.close()
            }
        }

    @Test
    fun clearingAllLocalDataRemovesEveryPhoto() =
        runBlocking<Unit> {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 100L }
                val photos = database.draftPhotoDao()
                photos.put(DraftPhotoEntity(BUDGET, "draft-1", 1L, receipt))
                photos.put(DraftPhotoEntity("other-budget", "draft-2", 2L, receipt))

                repository.clearAllLocalData()

                assertNull(photos.find(BUDGET, "draft-1"))
                assertNull(photos.find("other-budget", "draft-2"))
            } finally {
                database.close()
            }
        }
}
