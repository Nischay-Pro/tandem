package app.tandemforactual.data.planning

import androidx.room3.Room
import app.tandemforactual.data.actual.ZipArchive
import app.tandemforactual.data.actual.unlessOutOfMemory
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.database.closeDatabase
import app.tandemforactual.data.database.openTandemDatabase
import java.io.File
import java.nio.file.Files
import kotlin.io.encoding.Base64
import kotlin.random.Random
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** Backups with many receipt photos, on as little memory as a small phone gives one app. */
class LargeBackupTest {
    private val directory = Files.createTempDirectory("large-backup").toFile()
    private val scratch = File(directory, "scratch")
    private val database = "SQLite format 3\u0000".encodeToByteArray() + Random(1).nextBytes(2_000_000)
    private val metadata = """{"id":"b1","budgetName":"Household"}"""
    private val photo = Random(2).nextBytes(PHOTO_BYTES)
    private var files = 0

    @AfterTest
    fun cleanUp() {
        directory.deleteRecursively()
    }

    private fun record(index: Int): Triple<String, String, JsonObject> =
        Triple(
            "t$index",
            ReceiptPhotos.TYPE,
            JsonObject(
                mapOf(
                    "version" to JsonPrimitive("v"),
                    "parts" to JsonPrimitive((PHOTO_BYTES + ReceiptPhotos.PART_BYTES - 1) / ReceiptPhotos.PART_BYTES),
                    "size" to JsonPrimitive(PHOTO_BYTES),
                    "addedAt" to JsonPrimitive(index),
                ),
            ),
        )

    private fun planning(records: List<Triple<String, String, JsonObject>>): String =
        records.joinToString(",", """{"format":"tandem-planning-backup","version":1,"records":[""", "]}") { (id, type, body) ->
            """{"id":"$id","type":"$type","body":$body}"""
        }

    private fun photos(count: Int) = List(count) { BackupPhoto("t$it", PHOTO_BYTES, it.toLong()) { photo } }

    private fun build(
        count: Int,
        passphrase: String?,
        memory: Long = PHONE,
    ): BuiltBackup =
        runBlocking {
            BudgetBackupFile.build(database, metadata, planning(List(count, ::record)), passphrase, photos(count), memory)!!
        }

    private fun fileOf(bytes: ByteArray): String = File(directory, "backup-${files++}").also { it.writeBytes(bytes) }.path

    private fun open(
        path: String,
        passphrase: String?,
        memory: Long = SMALL,
    ) = BackupArchive.openFile(path, passphrase, scratch.path, memory)

    private fun assertRestores(
        count: Int,
        passphrase: String?,
    ) {
        val built = build(count, passphrase)
        assertEquals(0, built.photosLeftOut)
        val path = fileOf(built.bytes)
        val opened = open(path, passphrase) as OpenedBackup.Contents
        assertEquals(count, opened.photoIds.size)
        assertEquals(0, opened.photosMissing)
        val unpacked = BackupArchive.unpackPhotos(opened, passphrase, scratch.path, SMALL) as OpenedBackup.Contents
        assertEquals(count, unpacked.photoFiles.size)
        assertContentEquals(photo, File(unpacked.photoFiles.values.last()).readBytes())
        BackupArchive.discardPhotos(unpacked)
        assertEquals(emptyList(), scratch.list()?.toList())
    }

    @Test
    fun eightyPhotosAreWrittenAndReadBack() {
        assertRestores(80, null)
        assertRestores(80, PASSPHRASE)
    }

    @Test
    fun aThousandPhotosAreWrittenAndReadBack() {
        assertRestores(1_000, null)
        assertRestores(1_000, PASSPHRASE)
    }

    @Test
    fun theNewestPhotosGoInWhenTheMemoryCantHoldThemAll() {
        val built = build(200, null, 20L shl 20)
        val included = built.photosIncluded.size
        assertTrue(included in 1..199, "$included included")
        assertEquals(200 - included, built.photosLeftOut)
        assertEquals("t199", built.photosIncluded.first())

        val opened = open(fileOf(built.bytes), null) as OpenedBackup.Contents
        assertEquals(built.photosLeftOut, opened.photosMissing)
        val unpacked = BackupArchive.unpackPhotos(opened, null, scratch.path) as OpenedBackup.Contents
        assertEquals(included, unpacked.planningRecords!!.size)
        BackupArchive.discardPhotos(unpacked)
    }

    @Test
    fun aPhotoThatCantBeReadIsLeftOutAndCounted() {
        val unreadable = photos(1) + BackupPhoto("gone", PHOTO_BYTES, 5) { null }
        val built = runBlocking { BudgetBackupFile.build(database, metadata, null, PASSPHRASE, unreadable, PHONE)!! }
        assertEquals(listOf("t0"), built.photosIncluded)
        assertEquals(1, built.photosLeftOut)
        assertNull(BackupCheck.problem(built, PASSPHRASE, scratch.path, "b1", database.size))
    }

    @Test
    fun aBudgetPastThePhotosRoomIsStillBackedUp() {
        val built = build(3, null, memory = 1L shl 20)
        assertEquals(emptyList(), built.photosIncluded)
        assertEquals(3, built.photosLeftOut)
        assertNull(BackupCheck.problem(built, null, scratch.path, "b1", database.size))
    }

    @Test
    fun aDiskTooFullToCheckOrUnpackSaysSo() {
        val built = build(1, PASSPHRASE)
        val full = BackupFileProblem.NOT_ENOUGH_STORAGE
        assertEquals(full, BackupCheck.problem(built, PASSPHRASE, scratch.path, "b1", database.size, free = 1L))
        val opened = open(fileOf(built.bytes), PASSPHRASE) as OpenedBackup.Contents
        val unpacked = BackupArchive.unpackPhotos(opened, PASSPHRASE, scratch.path, free = 1L)
        assertEquals(OpenedBackup.Rejected(full), unpacked)
    }

    @Test
    fun aCheckThatCantWriteItsFileFailsAndLeavesNothing() {
        val built = build(1, null)
        val blocker = File(directory, "blocker").also { it.writeText("x") }
        val inside = File(blocker, "inside").path
        val problem = BackupCheck.problem(built, null, inside, "b1", database.size, free = Long.MAX_VALUE)
        assertEquals(BackupFileProblem.DAMAGED, problem)
        assertEquals(listOf("blocker"), directory.list()?.toList())
        assertEquals("x", blocker.readText())
    }

    @Test
    fun aDamagedPhotoDoesntStopTheRest() {
        val built = build(3, null)
        val bytes = built.bytes
        val middle = "receipts/t1".encodeToByteArray()
        val at = (0..bytes.size - middle.size).first { i -> middle.indices.all { bytes[i + it] == middle[it] } }
        bytes[at + middle.size + 100] = (bytes[at + middle.size + 100] + 1).toByte()

        assertEquals(BackupFileProblem.DAMAGED, BackupCheck.problem(built, null, scratch.path, "b1", database.size))
        val opened = open(fileOf(bytes), null) as OpenedBackup.Contents
        assertEquals(1, opened.photosMissing)
        assertEquals(setOf("t0", "t2"), opened.photoIds)
        val unpacked = BackupArchive.unpackPhotos(opened, null, scratch.path) as OpenedBackup.Contents
        assertEquals(listOf("t0", "t2"), unpacked.planningRecords!!.map { it.first })
        BackupArchive.discardPhotos(unpacked)
    }

    @Test
    fun aBackupCantNameFilesOnTheDevice() =
        runBlocking {
            val victim = File(directory, "victim").also { it.writeText("keep me!") }
            val receipt = """"version":"v","parts":1,"size":8,"addedAt":1,"file":"${victim.path}""""
            val hostile =
                """{"format":"tandem-planning-backup","version":1,"records":[""" +
                    """{"id":"g","type":"planning.savings_goal","body":{"file":"${victim.path}"}},""" +
                    """{"id":"p","type":"planning.receipt","body":{$receipt}}]}"""
            val zip = ZipArchive.write(mapOf("db.sqlite" to database, "tandem-planning.json" to hostile.encodeToByteArray()))
            val target = openTandemDatabase(Room.inMemoryDatabaseBuilder<TandemDatabase>().setQueryCoroutineContext(Dispatchers.IO))
            try {
                val store = PlanningStore(target.planningRecordDao(), "b1", PlanningCipher(PlanningCipher.newKey())) { 1L }
                listOf(hostile.encodeToByteArray(), zip).forEach { bytes ->
                    val opened = open(fileOf(bytes), null) as OpenedBackup.Contents
                    assertEquals(emptyMap(), opened.photoFiles)
                    val unpacked = BackupArchive.unpackPhotos(opened, null, scratch.path) as OpenedBackup.Contents
                    assertEquals(emptyMap(), unpacked.photoFiles)
                    store.putAll(target, unpacked.planningRecords!!, unpacked.photoFiles) {}
                    BackupArchive.discardPhotos(unpacked)
                    assertNull(ReceiptPhotos(store, { 1L }).load("p"))
                    assertEquals("keep me!", victim.readText())
                }
            } finally {
                target.closeDatabase()
            }
        }

    @Test
    fun aPhotoEntryLargerThanAnyKeptPhotoIsNeverUnpacked() {
        val large = ByteArray(ReceiptPhotos.MAX_PHOTO_BYTES + 1)
        val zip =
            ZipArchive.write(
                mapOf(
                    "db.sqlite" to database,
                    "tandem-planning.json" to planning(listOf(record(0))).encodeToByteArray(),
                    "receipts/t0" to large,
                    "receipts/nobody" to photo,
                ),
            )
        val opened = open(fileOf(zip), null) as OpenedBackup.Contents
        assertEquals(setOf("nobody"), opened.photoIds)
        assertEquals(1, opened.photosMissing)
        val unpacked = BackupArchive.unpackPhotos(opened, null, scratch.path) as OpenedBackup.Contents
        assertEquals(emptyList(), scratch.list()?.toList().orEmpty())
        assertEquals(emptyList(), unpacked.planningRecords)
        assertEquals(emptyMap(), unpacked.photoFiles)
    }

    @Test
    fun entriesThisVersionDoesntKnowArePassedOver() {
        val zip =
            ZipArchive.write(
                mapOf(
                    "db.sqlite" to database,
                    "metadata.json" to metadata.encodeToByteArray(),
                    "pending-changes.json" to "[]".encodeToByteArray(),
                    "later/more.bin" to photo,
                ),
            )
        val sealed = ZipArchive.ByteSink(BackupSeal.sealedSize(zip.size))
        BackupSeal.Writer(PASSPHRASE, sealed::bytes).apply {
            write(zip)
            finish()
        }
        listOf(zip to null, sealed.toByteArray() to PASSPHRASE).forEach { (bytes, passphrase) ->
            val path = fileOf(bytes)
            val opened = open(path, passphrase) as OpenedBackup.Contents
            assertEquals("b1", opened.budgetId)
            val unpacked = BackupArchive.unpackDatabase(path, passphrase, scratch.path, opened.databaseSize)
            assertContentEquals(database, File((unpacked as UnpackedDatabase.Ready).path).readBytes())
            BackupArchive.discard(unpacked.path)
        }
    }

    /** What versions before this one wrote: every photo in parts in the planning text. */
    private fun oldPlanning(count: Int): String {
        val part = Base64.encode(Random(3).nextBytes(ReceiptPhotos.PART_BYTES))
        val parts =
            List(count * 5) {
                Triple("t${it / 5}.v.${it % 5}", ReceiptPhotos.PART_TYPE, JsonObject(mapOf("data" to JsonPrimitive(part))))
            }
        return planning(List(count, ::record) + parts)
    }

    @Test
    fun aLargePlanningTextOpensAsFarAsMemoryAllows() {
        val text = oldPlanning(80)
        assertTrue(text.length > MAX_TEXT_BACKUP_BYTES)
        val zip = runBlocking { BudgetBackupFile.build(database, metadata, text, null, memory = PHONE * 2)!!.bytes }
        listOf(fileOf(zip), fileOf(text.encodeToByteArray())).forEach { path ->
            val opened = open(path, null, PHONE) as OpenedBackup.Contents
            assertEquals(0, opened.photosMissing)
            assertEquals(480, opened.planningRecords!!.size)
            assertEquals(OpenedBackup.Rejected(BackupFileProblem.TOO_LARGE), open(path, null, SMALL))
        }
    }

    @Test
    fun aRestoredPhotoIsKeptAgain() =
        runBlocking {
            val from = openTandemDatabase(Room.inMemoryDatabaseBuilder<TandemDatabase>().setQueryCoroutineContext(Dispatchers.IO))
            val to = openTandemDatabase(Room.inMemoryDatabaseBuilder<TandemDatabase>().setQueryCoroutineContext(Dispatchers.IO))
            try {
                val cipher = PlanningCipher(PlanningCipher.newKey())
                val source = PlanningStore(from.planningRecordDao(), "b1", cipher) { 1_000L }
                ReceiptPhotos(source, { 1_000L }).save("txn", photo)
                val records = source.backupRecords()
                assertEquals(listOf(ReceiptPhotos.TYPE), records.map { it.second })
                val built =
                    assertNotNull(
                        BudgetBackupFile.build(database, metadata, planning(records), null, source.backupPhotos(records)),
                    )
                val opened = open(fileOf(built.bytes), null) as OpenedBackup.Contents
                val unpacked = BackupArchive.unpackPhotos(opened, null, scratch.path) as OpenedBackup.Contents

                val target = PlanningStore(to.planningRecordDao(), "b1", cipher) { 2_000L }
                target.putAll(to, unpacked.planningRecords!!, unpacked.photoFiles) {}

                assertContentEquals(photo, ReceiptPhotos(target, { 2_000L }).load("txn"))
                BackupArchive.discardPhotos(unpacked)

                // The files are gone now, so nothing of the photo is saved a second time.
                val empty = PlanningStore(from.planningRecordDao(), "b2", cipher) { 3_000L }
                empty.putAll(from, unpacked.planningRecords, unpacked.photoFiles) {}
                assertEquals(emptyList(), empty.backupRecords())
            } finally {
                from.closeDatabase()
                to.closeDatabase()
            }
        }

    @Test
    fun photosCantBeUnpackedFromAFileThatIsGoneOrChanged() {
        val built = build(1, PASSPHRASE)
        val path = fileOf(built.bytes)
        val opened = open(path, PASSPHRASE) as OpenedBackup.Contents

        fun unpacked(
            backup: OpenedBackup.Contents,
            passphrase: String?,
            into: String = scratch.path,
        ) = (BackupArchive.unpackPhotos(backup, passphrase, into) as OpenedBackup.Rejected).problem

        assertEquals(BackupFileProblem.DAMAGED, unpacked(opened, "wrong passphrase"))
        assertEquals(BackupFileProblem.DAMAGED, unpacked(opened, null))
        val blocker = File(directory, "blocker").also { it.writeText("x") }
        val readable = open(fileOf(build(1, null).bytes), null) as OpenedBackup.Contents
        assertEquals(BackupFileProblem.DAMAGED, unpacked(readable, null, File(blocker, "inside").path))
        File(path).writeBytes("PK not a zip".encodeToByteArray())
        assertEquals(BackupFileProblem.DAMAGED, unpacked(opened, null))
        File(path).delete()
        assertEquals(BackupFileProblem.NOT_A_BACKUP, unpacked(opened, PASSPHRASE))
    }

    /** A 256 MB heap takes a budget of about 106 MB, and of 74 MB with a passphrase; these are just under. */
    @Test
    fun theLargestBudgetsAPhoneTakesAreWrittenAndOpened() {
        listOf(null to PLAIN_BUDGET, PASSPHRASE to SEALED_BUDGET).forEach { (passphrase, size) ->
            val large = budgetOf(size)
            val built = runBlocking { BudgetBackupFile.build(large, metadata, null, passphrase, memory = PHONE)!! }
            assertNull(BackupCheck.problem(built, passphrase, scratch.path, "b1", size))
        }
    }

    @Test
    fun aBudgetTheHeapHasNoRoomForIsRefused() {
        val large = budgetOf(SEALED_BUDGET)
        val ballast = generateSequence { unlessOutOfMemory { ByteArray(BALLAST_BYTES) } }.toMutableList()
        try {
            // Room again for everything but a second copy of the budget.
            repeat(SPARE_BLOCKS) { ballast.removeLast() }
            assertNull(runBlocking { BudgetBackupFile.build(large, metadata, null, null, memory = PHONE) })
        } finally {
            ballast.clear()
        }
    }

    private fun budgetOf(size: Int) = ByteArray(size).also { database.copyInto(it, endIndex = SQLITE_HEADER_BYTES) }

    private companion object {
        const val PHOTO_BYTES = 150_000
        const val PASSPHRASE = "correct horse"

        /** What an app with a 256 MB heap has for a budget file, and far less. */
        const val PHONE = (256L - 80) shl 20
        const val SMALL = 8L shl 20
        const val PLAIN_BUDGET = 100 shl 20
        const val SEALED_BUDGET = 70 shl 20
        const val SQLITE_HEADER_BYTES = 16
        const val BALLAST_BYTES = 8 shl 20
        const val SPARE_BLOCKS = 4
    }
}
