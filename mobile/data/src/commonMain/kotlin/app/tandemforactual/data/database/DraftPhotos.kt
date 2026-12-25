package app.tandemforactual.data.database

import androidx.room3.Dao
import androidx.room3.Entity
import androidx.room3.Query
import androidx.room3.Upsert
import androidx.room3.migration.Migration
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.execSQL

/**
 * The receipt photo of a new transaction that isn't saved yet. It lives only in this device's database for the budget, in
 * no backup and in no sync, and goes when the transaction is written, discarded or the budget leaves the device.
 */
@Entity(tableName = "draft_photos", primaryKeys = ["budgetId", "draftId"])
class DraftPhotoEntity(
    val budgetId: String,
    val draftId: String,
    val addedAtEpochMs: Long,
    val jpeg: ByteArray,
)

@Dao
interface DraftPhotoDao {
    @Upsert
    suspend fun put(photo: DraftPhotoEntity)

    @Query("SELECT * FROM draft_photos WHERE budgetId = :budgetId AND draftId = :draftId")
    suspend fun find(
        budgetId: String,
        draftId: String,
    ): DraftPhotoEntity?

    @Query("DELETE FROM draft_photos WHERE budgetId = :budgetId AND draftId = :draftId")
    suspend fun delete(
        budgetId: String,
        draftId: String,
    ): Int

    @Query("DELETE FROM draft_photos WHERE NOT (budgetId = :budgetId AND draftId = :draftId)")
    suspend fun deleteExcept(
        budgetId: String,
        draftId: String,
    ): Int

    @Query("DELETE FROM draft_photos WHERE budgetId = :budgetId")
    suspend fun deleteBudget(budgetId: String): Int

    @Query("DELETE FROM draft_photos")
    suspend fun deleteAll(): Int
}

/** Adds the table that keeps an unsaved transaction's receipt photo on the device. */
internal val ADD_DRAFT_PHOTOS_16_TO_17: Migration =
    object : Migration(16, 17) {
        override suspend fun migrate(connection: SQLiteConnection) {
            connection.execSQL(
                "CREATE TABLE IF NOT EXISTS `draft_photos` (`budgetId` TEXT NOT NULL, `draftId` TEXT NOT NULL, " +
                    "`addedAtEpochMs` INTEGER NOT NULL, `jpeg` BLOB NOT NULL, PRIMARY KEY(`budgetId`, `draftId`))",
            )
        }
    }
