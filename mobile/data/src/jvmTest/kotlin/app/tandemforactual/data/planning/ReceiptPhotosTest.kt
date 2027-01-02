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
import kotlinx.coroutines.flow.onEach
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
    fun listingUnsentChangesNeverReadsThePartsOfAPhoto() =
        photosTest {
            photos.save("txn", bytes(ReceiptPhotos.PART_BYTES * 2 + 10))
            val read = mutableListOf<PlanningMessageEntity>()
            val opened = mutableListOf<String>()
            val counting =
                object : PlanningRecordDao by dao {
                    override fun observePendingBut(
                        budgetId: String,
                        recordType: String,
                    ) = dao.observePendingBut(budgetId, recordType).onEach { read += it }

                    override suspend fun find(
                        budgetId: String,
                        recordId: String,
                    ) = dao.find(budgetId, recordId).also { opened += recordId }

                    override suspend fun pendingIn(
                        budgetId: String,
                        cells: List<String>,
                    ): List<PlanningMessageEntity> = error("reads contents")

                    override suspend fun allMessages(budgetId: String): List<PlanningMessageEntity> = error("reads contents")

                    override suspend fun messagesFor(
                        budgetId: String,
                        recordId: String,
                    ): List<PlanningMessageEntity> = error("reads contents")

                    override suspend fun messagesPage(
                        budgetId: String,
                        limit: Int,
                        offset: Int,
                    ): List<PlanningMessageEntity> = error("reads contents")
                }

            val listed = PlanningStore(counting, "budget", store.cipher) { clock }.pendingChanges().first()

            assertEquals(listOf("txn"), listed.map { it.recordId })
            assertEquals(listOf("txn"), opened)
            assertEquals(setOf(ReceiptPhotos.TYPE), read.map { it.recordType }.toSet())
            assertTrue(dao.pendingMessages("budget").any { it.recordType == ReceiptPhotos.PART_TYPE })
        }

    @Test
    fun aPhotoWhosePartsAreRefusedStaysListedOnceItsRecordIsSent() =
        devices(1) { server, (phone) ->
            val photos = ReceiptPhotos(phone.store, { 1_000L }) { "v1" }
            photos.save("txn.with.dots", bytes(ReceiptPhotos.PART_BYTES + 1))
            val parts = phone.dao.pendingMessages("b").filter { it.recordType == ReceiptPhotos.PART_TYPE }
            server.refused += parts.map { it.cell }

            phone.sync()

            assertEquals(
                setOf(ReceiptPhotos.PART_TYPE),
                phone.dao
                    .pendingMessages("b")
                    .map { it.recordType }
                    .toSet(),
            )
            val waiting =
                phone.store
                    .pendingChanges()
                    .first()
                    .single()
            assertEquals(ReceiptPhotos.TYPE to "txn.with.dots", waiting.recordType to waiting.recordId)
            assertEquals(waiting.record?.keys?.toList(), waiting.fields)
            assertTrue("version" in waiting.fields)

            server.refused.clear()
            phone.sync()
            assertEquals(emptyList(), phone.store.pendingChanges().first())
        }

    @Test
    fun aDeletedPhotoWithOnlyItsPartsLeftToDeleteIsListedAsDeleted() =
        photosTest {
            photos.save("txn", bytes(ReceiptPhotos.PART_BYTES + 1))
            dao.pendingMessages("budget").forEach { dao.markSent("budget", it.cell, it.timestamp) }
            photos.delete("txn")
            dao
                .pendingMessages("budget")
                .filter { it.recordType == ReceiptPhotos.TYPE }
                .forEach { dao.markSent("budget", it.cell, it.timestamp) }

            val waiting = store.pendingChanges().first().single()

            assertEquals(ReceiptPhotos.TYPE to "txn", waiting.recordType to waiting.recordId)
            assertNull(waiting.record)
            assertEquals(emptyList(), waiting.fields)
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
            assertFailsWith<IllegalArgumentException> { photos.save("txn", ByteArray(ReceiptPhotos.MAX_PHOTO_BYTES + 1)) }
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
            store.put("no-date", ReceiptPhotos.TYPE, JsonObject(index("v", parts = 1, size = 1) - "addedAt"))

            listOf("no-version", "no-parts", "too-big", "too-many", "no-date").forEach { assertNull(photos.load(it), it) }
            assertEquals(emptyMap(), photos.attached().first())
            assertEquals(0, photos.removeOrphans(0, emptyMap(), { emptySet() }, { it }).removed)
        }

    @Test
    fun removesPhotosOfDeletedTransactionsAfterTheGracePeriodFromThisDevicesFirstSight() =
        photosTest {
            val untouched = photos.removeOrphans(100, mapOf("old" to 1L), { error("not asked") }, { error("not asked") })
            assertEquals(0 to emptyMap<String, Long>(), untouched.removed to untouched.firstSeen)
            photos.save("kept", bytes(3))
            photos.save("gone", bytes(3))
            photos.save("missing", bytes(3))
            clock = 1_100
            var asked = emptySet<String>()

            val first =
                photos.removeOrphans(
                    100,
                    emptyMap(),
                    { keys ->
                        asked = keys
                        setOf("kept")
                    },
                    { setOf("gone", "kept") },
                )

            assertEquals(setOf("kept", "gone", "missing"), asked)
            assertEquals(0, first.removed)
            assertEquals(mapOf("gone" to 1_100L), first.firstSeen)
            clock = 1_150
            val second = photos.removeOrphans(100, first.firstSeen, { setOf("kept") }, { setOf("gone") })
            assertEquals(0 to first.firstSeen, second.removed to second.firstSeen)
            clock = 1_200
            val third = photos.removeOrphans(100, second.firstSeen, { setOf("kept") }, { setOf("gone") })
            assertEquals(1 to emptyMap<String, Long>(), third.removed to third.firstSeen)
            assertEquals(setOf("kept", "missing"), photos.attached().first().keys)
        }

    @Test
    fun anotherDevicesOldMarkAloneRemovesNothing() =
        photosTest {
            photos.save("txn", bytes(3))
            // Marked by a device whose clock is far behind this one.
            store.put(
                "txn",
                ReceiptPhotos.TYPE,
                JsonObject(checkNotNull(store.find("txn")) + ("orphanedAt" to JsonPrimitive(1L))),
            )
            clock = 1_000_000

            assertEquals(0, photos.removeOrphans(100, emptyMap(), { emptySet() }, { emptySet() }).removed)
            val seen = photos.removeOrphans(100, emptyMap(), { emptySet() }, { setOf("txn") })

            assertEquals(0, seen.removed)
            assertEquals(mapOf("txn" to 1_000_000L), seen.firstSeen)
        }

    @Test
    fun aPhotoWhoseTransactionComesBackKeepsItsPhoto() =
        photosTest {
            photos.save("txn", bytes(3))
            clock = 1_100
            val gone = photos.removeOrphans(100, emptyMap(), { emptySet() }, { setOf("txn") })
            clock = 1_300
            val back = photos.removeOrphans(100, gone.firstSeen, { setOf("txn") }, { emptySet() })

            assertEquals(0 to emptyMap<String, Long>(), back.removed to back.firstSeen)
            assertNull(checkNotNull(store.find("txn"))["orphanedAt"])
            assertEquals(3, photos.load("txn")?.size)
        }

    @Test
    fun saysWhichPhotosAreDueWithoutRemovingThem() =
        photosTest {
            assertNull(photos.due(addedBefore = Long.MAX_VALUE, limitBytes = 0))
            repeat(4) {
                clock = 1_000L + it
                photos.save("t$it", bytes(10))
            }

            assertNull(photos.due(null, null))
            assertNull(photos.due(1_000, 40))
            val one = checkNotNull(photos.due(1_001, null))
            assertEquals(setOf("t0"), one.byAge)
            assertTrue(!one.unusuallyMany)
            val both = checkNotNull(photos.due(1_001, 25))
            assertEquals(setOf("t0") to setOf("t1"), both.byAge to both.bySize)
            assertEquals(1_000L to 1_001L, both.firstAddedAt to both.lastAddedAt)
            assertTrue(both.unusuallyMany)
            assertEquals(4, photos.attached().first().size)
        }

    @Test
    fun moreThanTwentyAtOnceIsUnusualHoweverManyThereAre() =
        photosTest {
            repeat(100) {
                clock = 1_000L + it
                photos.save("t$it", bytes(1))
            }

            assertTrue(!checkNotNull(photos.due(1_020, null)).unusuallyMany)
            assertTrue(checkNotNull(photos.due(1_021, null)).unusuallyMany)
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

    @Test
    fun photosAreOffUntilTurnedOnAndKeepTheirSettings() =
        photosTest {
            assertEquals(ReceiptPhotoSettings(), photos.settings().first())
            val chosen =
                ReceiptPhotoSettings(
                    keep = true,
                    quality = ReceiptPhotoQuality.HIGH,
                    colour = true,
                    keepMonths = 0,
                    limitMegabytes = 0,
                    includeInBackups = false,
                )
            photos.save(chosen)
            assertEquals(chosen, photos.settings().first())
            store.put(
                "receipt-settings",
                ReceiptPhotos.SETTINGS_TYPE,
                JsonObject(mapOf("keepMonths" to JsonPrimitive(-3), "quality" to JsonPrimitive("HUGE"), "keep" to JsonPrimitive("maybe"))),
            )
            assertEquals(ReceiptPhotoSettings(), photos.settings().first())
        }

    @Test
    fun backupsLeavePhotosOutOnlyWhenTheSettingsSaySo() =
        photosTest {
            photos.save("txn", bytes(3))
            // The parts stay out: a backup holds each photo as a file of its own.
            assertEquals(listOf(ReceiptPhotos.TYPE), store.backupRecords().map { it.second })
            photos.save(ReceiptPhotoSettings(includeInBackups = true))
            assertEquals(2, store.backupRecords().size)
            photos.save(ReceiptPhotoSettings(includeInBackups = false))
            assertEquals(listOf(ReceiptPhotos.SETTINGS_TYPE), store.backupRecords().map { it.second })
        }

    @Test
    fun aStorageLimitCountsTheOldestPhotosFirst() =
        photosTest {
            photos.save("b-first", bytes(100))
            photos.save("a-first", bytes(100))
            clock = 2_000
            photos.save("newest", bytes(100))

            assertNull(photos.due(null, 300))
            assertEquals(setOf("a-first"), photos.due(null, 250)?.bySize)
            assertEquals(setOf("a-first", "b-first", "newest"), photos.due(null, 0)?.bySize)
        }

    @Test
    fun countsPhotosAndRemovesOldOnesOrAll() =
        photosTest {
            assertEquals(ReceiptPhotoUsage(0, 0), photos.usage().first())
            photos.save("old", bytes(ReceiptPhotos.PART_BYTES + 5))
            clock = 5_000
            photos.save("new", bytes(10))
            store.put("damaged", ReceiptPhotos.TYPE, JsonObject(emptyMap()))

            assertEquals(ReceiptPhotoUsage(2, ReceiptPhotos.PART_BYTES + 15L), photos.usage().first())
            assertEquals(setOf("old"), photos.due(2_000, null)?.byAge)
            assertEquals(2, photos.deleteAll())
            assertEquals(0, photos.deleteAll())
            assertEquals(ReceiptPhotoUsage(0, 0), photos.usage().first())
            assertEquals(listOf("damaged"), live())
        }

    @Test
    fun photosAddedWithATandemIdMoveToTheActualIdKeepingTheirAge() =
        photosTest {
            val earlierIds = List(3) { "tandem:00000000-0000-4000-8000-00000000000$it" }
            val (a, b, c) = earlierIds
            assertEquals(0, photos.adoptActualIds { error("not asked without waiting photos") })
            photos.save(a, bytes(5))
            photos.save(b, bytes(6))
            photos.save(c, bytes(7))
            photos.save("actual-c", bytes(8))
            store.delete("$b.v2.0", ReceiptPhotos.PART_TYPE)
            photos.save("actual-1", bytes(9))
            clock = 9_000
            var asked = emptySet<String>()

            val moved =
                photos.adoptActualIds { keys ->
                    asked = keys
                    mapOf(a to "actual-a", b to "actual-b", c to "actual-c")
                }

            assertEquals(earlierIds.toSet(), asked)
            assertEquals(2, moved)
            assertEquals(setOf("actual-a", "actual-c", "actual-1", b), photos.attached().first().keys)
            assertContentEquals(bytes(5), photos.load("actual-a"))
            assertContentEquals(bytes(8), photos.load("actual-c"))
            assertEquals(4, photos.due(1_001, null)?.byAge?.size)
        }

    private fun index(
        version: String,
        parts: Int,
        size: Int,
    ) = JsonObject(
        mapOf(
            "version" to JsonPrimitive(version),
            "parts" to JsonPrimitive(parts),
            "size" to JsonPrimitive(size),
            "addedAt" to JsonPrimitive(1_000L),
        ),
    )
}
