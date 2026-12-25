package app.tandemforactual.data.database

import androidx.room3.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import java.io.File
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking

/** An unsaved transaction's photo is kept per budget on the device, and the upgrade from schema 16 adds its table. */
class DraftPhotoTest {
    private fun open(file: File) =
        openTandemDatabase(Room.databaseBuilder<TandemDatabase>(name = file.path).setQueryCoroutineContext(Dispatchers.IO))

    private fun withDatabase(block: suspend (TandemDatabase) -> Unit) =
        runBlocking {
            val file = File.createTempFile("tandem-draft-photo-", ".db").apply { delete() }
            try {
                val database = open(file)
                try {
                    block(database)
                } finally {
                    database.close()
                }
            } finally {
                listOf("", "-wal", "-shm").forEach { File(file.path + it).delete() }
            }
        }

    @Test
    fun keepsAPhotoPerBudgetAndDraftAndRemovesItByDraftBudgetOrAge() =
        withDatabase { database ->
            val photos = database.draftPhotoDao()
            photos.put(DraftPhotoEntity("budget-1", "draft-1", 100L, byteArrayOf(1, 2)))
            photos.put(DraftPhotoEntity("budget-1", "draft-2", 200L, byteArrayOf(3)))
            photos.put(DraftPhotoEntity("budget-2", "draft-1", 300L, byteArrayOf(4)))

            assertContentEquals(byteArrayOf(1, 2), photos.find("budget-1", "draft-1")?.jpeg)
            photos.delete("budget-1", "draft-1")
            assertNull(photos.find("budget-1", "draft-1"))
            photos.deleteExcept("budget-2", "draft-1")
            assertNull(photos.find("budget-1", "draft-2"))
            assertContentEquals(byteArrayOf(4), photos.find("budget-2", "draft-1")?.jpeg)
            photos.deleteBudget("budget-2")
            assertNull(photos.find("budget-2", "draft-1"))
        }

    @Test
    fun upgradingFromSixteenAddsTheTableAndKeepsTheExistingData() =
        runBlocking {
            val file = File.createTempFile("tandem-draft-photo-16-", ".db").apply { delete() }
            try {
                open(file).apply {
                    appPreferenceDao().putAll(listOf(AppPreferenceEntity("theme", "dark")))
                    close()
                }
                val connection = BundledSQLiteDriver().open(file.path)
                try {
                    listOf(
                        "DROP TABLE draft_photos",
                        "DROP INDEX index_budget_records_budgetId_recordType_amountMinor",
                        "ALTER TABLE budget_records DROP COLUMN searchText",
                        "ALTER TABLE budget_records DROP COLUMN searchTags",
                        "UPDATE room_master_table SET identity_hash = '$VERSION_16_IDENTITY'",
                        "PRAGMA user_version = 16",
                    ).forEach(connection::execSQL)
                } finally {
                    connection.close()
                }

                val database = open(file)
                try {
                    val photos = database.draftPhotoDao()
                    photos.put(DraftPhotoEntity("budget", "draft", 1L, byteArrayOf(9)))
                    assertEquals(1, photos.find("budget", "draft")?.jpeg?.size)
                    assertEquals(listOf(AppPreferenceEntity("theme", "dark")), database.appPreferenceDao().readAll())
                } finally {
                    database.close()
                }
            } finally {
                listOf("", "-wal", "-shm").forEach { File(file.path + it).delete() }
            }
        }

    private companion object {
        const val VERSION_16_IDENTITY = "b0094c44f63a1a6d503857e91d5a12d3"
    }
}
