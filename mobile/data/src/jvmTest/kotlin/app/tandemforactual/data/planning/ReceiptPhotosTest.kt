package app.tandemforactual.data.planning

import androidx.room3.Room
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.database.openTandemDatabase
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

class ReceiptPhotosTest {
    private fun photosTest(block: suspend Fixture.() -> Unit) =
        runBlocking {
            val db = openTandemDatabase(Room.inMemoryDatabaseBuilder<TandemDatabase>().setQueryCoroutineContext(Dispatchers.IO))
            try {
                Fixture(db.planningRecordDao()).block()
            } finally {
                db.close()
            }
        }

    private class Fixture(
        val dao: PlanningRecordDao,
    ) {
        var clock = 1_000L
        private var versions = 0
        val store = PlanningStore(dao, "budget", PlanningCipher(PlanningCipher.newKey())) { clock }
        val photos = ReceiptPhotos(store, { clock }) { "v${++versions}" }

        suspend fun live(): List<String> =
            dao
                .all("budget")
                .filter { !it.deleted }
                .map { it.recordId }
                .sorted()
    }

    private fun bytes(size: Int) = ByteArray(size) { (it % 251).toByte() }

    @Test
    fun keepsAPhotoInPartsAndReadsItBack() =
        photosTest {
            val jpeg = bytes(ReceiptPhotos.PART_BYTES * 2 + 10)
            photos.save("txn", jpeg)

            assertContentEquals(jpeg, photos.load("txn"))
            assertEquals(listOf("txn", "txn.v1.0", "txn.v1.1", "txn.v1.2"), live())
            assertEquals(mapOf("txn" to "v1"), photos.attached().first())
            assertEquals("txn", photos.keyFor(listOf("other", "txn")))
            assertNull(photos.keyFor(listOf("other")))
            assertNull(photos.load("other"))
            assertTrue(dao.all("budget").all { it.recordType.startsWith("planning.") })
        }

    @Test
    fun replacingAPhotoRemovesTheOldParts() =
        photosTest {
            photos.save("txn", bytes(ReceiptPhotos.PART_BYTES + 1))
            val smaller = bytes(5)
            photos.save("txn", smaller)

            assertContentEquals(smaller, photos.load("txn"))
            assertEquals(listOf("txn", "txn.v2.0"), live())
        }

    @Test
    fun removingAPhotoRemovesEveryPart() =
        photosTest {
            photos.delete("txn")
            photos.save("txn", bytes(ReceiptPhotos.PART_BYTES + 1))
            photos.delete("txn")

            assertEquals(emptyList(), live())
            assertNull(photos.load("txn"))
            assertFailsWith<IllegalArgumentException> { photos.save("txn", ByteArray(0)) }
        }

    @Test
    fun aPhotoThatHasNotFullyArrivedIsNotShown() =
        photosTest {
            photos.save("missing", bytes(ReceiptPhotos.PART_BYTES + 1))
            store.delete("missing.v1.1", ReceiptPhotos.PART_TYPE)
            photos.save("empty", bytes(3))
            store.put("empty.v2.0", ReceiptPhotos.PART_TYPE, JsonObject(emptyMap()))
            photos.save("garbled", bytes(3))
            store.put("garbled.v3.0", ReceiptPhotos.PART_TYPE, JsonObject(mapOf("data" to JsonPrimitive("%%%"))))
            photos.save("short", bytes(3))
            store.put("short", ReceiptPhotos.TYPE, index("v4", parts = 1, size = 2))

            listOf("missing", "empty", "garbled", "short").forEach { assertNull(photos.load(it), it) }
        }

    @Test
    fun ignoresDamagedPhotoRecords() =
        photosTest {
            store.put("no-version", ReceiptPhotos.TYPE, JsonObject(mapOf("parts" to JsonPrimitive(1), "size" to JsonPrimitive(1))))
            store.put("no-parts", ReceiptPhotos.TYPE, index("v", parts = 0, size = 1))
            store.put("too-big", ReceiptPhotos.TYPE, index("v", parts = 1, size = ReceiptPhotos.PART_BYTES + 1))
            store.put("too-many", ReceiptPhotos.TYPE, index("v", parts = 65, size = 1))

            listOf("no-version", "no-parts", "too-big", "too-many").forEach { assertNull(photos.load(it), it) }
            assertEquals(emptyMap(), photos.attached().first())
            assertEquals(0, photos.removeOrphans(0) { emptySet() })
        }

    @Test
    fun removesPhotosOfTransactionsThatAreGone() =
        photosTest {
            assertEquals(0, photos.removeOrphans(100) { error("not asked without photos") })
            photos.save("kept", bytes(3))
            photos.save("gone", bytes(3))
            photos.save("tandem:old", bytes(3))
            clock = 1_050
            photos.save("tandem:new", bytes(3))
            store.put("tandem:undated", ReceiptPhotos.TYPE, index("v9", parts = 1, size = 1))
            clock = 1_100
            var asked = emptySet<String>()

            val removed =
                photos.removeOrphans(100) { keys ->
                    asked = keys
                    setOf("kept")
                }

            assertEquals(setOf("kept", "gone", "tandem:old", "tandem:new", "tandem:undated"), asked)
            assertEquals(3, removed)
            assertEquals(setOf("kept", "tandem:new"), photos.attached().first().keys)
        }

    @Test
    fun eachSaveGetsItsOwnVersion() =
        runBlocking {
            val db = openTandemDatabase(Room.inMemoryDatabaseBuilder<TandemDatabase>().setQueryCoroutineContext(Dispatchers.IO))
            try {
                val dao = db.planningRecordDao()
                val photos = ReceiptPhotos(PlanningStore(dao, "budget", PlanningCipher(PlanningCipher.newKey())) { 1L }, { 1L })
                photos.save("txn", bytes(3))
                val first = dao.all("budget").single { it.recordType == ReceiptPhotos.PART_TYPE }.recordId
                photos.save("txn", bytes(4))
                val second = dao.all("budget").single { it.recordType == ReceiptPhotos.PART_TYPE && !it.deleted }.recordId

                assertNotEquals(first, second)
                assertContentEquals(bytes(4), photos.load("txn"))
            } finally {
                db.close()
            }
        }

    private fun index(
        version: String,
        parts: Int,
        size: Int,
    ) = JsonObject(mapOf("version" to JsonPrimitive(version), "parts" to JsonPrimitive(parts), "size" to JsonPrimitive(size)))
}
