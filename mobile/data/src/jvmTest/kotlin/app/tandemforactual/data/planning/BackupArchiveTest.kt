package app.tandemforactual.data.planning

import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import app.tandemforactual.data.actual.ZipArchive
import app.tandemforactual.data.actual.freeStorageBytes
import java.io.File
import kotlin.io.path.createTempDirectory
import kotlin.io.path.createTempFile
import kotlin.random.Random
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.io.files.Path
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

class BackupArchiveTest {
    private val scratch = createTempDirectory("backup-archive").toFile()
    private val input = createTempDirectory("backup-input").toFile()
    private var counter = 0
    private val database = sqliteDatabase()
    private val metadata = """{"id":"b1","budgetName":"Household","exportedBy":"Tandem","exportedAt":1764163200000}"""
    private val planning =
        """{"format":"tandem-planning-backup","version":1,"budgetId":"b1","budgetName":"Household","createdOn":"2026-11-26",""" +
            """"records":[{"id":"g1","type":"planning.savings_goal","body":{"name":"Trip"}},""" +
            """{"id":"p1","type":"profile.jurisdiction_period","body":{}},{"id":"x","type":"budget.transaction","body":{}}]}"""
    private val records =
        listOf(
            Triple("g1", "planning.savings_goal", JsonObject(mapOf("name" to JsonPrimitive("Trip")))),
            Triple("p1", "profile.jurisdiction_period", JsonObject(emptyMap())),
        )
    private val opened =
        OpenedBackup.Contents(
            BACKUP,
            metadata,
            records,
            "b1",
            "Household",
            "2026-11-26",
            1764163200000,
            databaseSize = database.size.toLong(),
        )

    @AfterTest
    fun cleanUp() {
        scratch.deleteRecursively()
        input.deleteRecursively()
    }

    private fun fileOf(bytes: ByteArray): String = File(input, "picked-${counter++}").also { it.writeBytes(bytes) }.path

    /** What opening [bytes] gives, with nothing left in the scratch folder and the backup's file standing as [BACKUP]. */
    private fun read(
        bytes: ByteArray,
        passphrase: String?,
    ): OpenedBackup {
        val path = fileOf(bytes)
        val result = BackupArchive.openFile(path, passphrase, scratch.path)
        assertEquals(emptyList(), scratch.list()?.toList())
        return if (result is OpenedBackup.Contents && result.backupPath != null) {
            assertEquals(path, result.backupPath)
            result.copy(backupPath = BACKUP)
        } else {
            result
        }
    }

    private fun unpacked(
        bytes: ByteArray,
        passphrase: String?,
    ): UnpackedDatabase {
        val path = fileOf(bytes)
        val opened = BackupArchive.openFile(path, passphrase, scratch.path) as OpenedBackup.Contents
        return BackupArchive.unpackDatabase(path, passphrase, scratch.path, opened.databaseSize)
    }

    @Test
    fun opensPlainBudgetBackups() {
        assertEquals(opened, read(backupBytes(database, metadata, planning, null), null))
        val budgetOnly = read(backupBytes(database, metadata, null, null), "ignored")
        assertEquals(opened.copy(planningRecords = null, createdOn = null), budgetOnly)
    }

    private fun inputsOf(bytes: ByteArray) = (read(bytes, null) as OpenedBackup.Contents).planningInputs

    @Test
    fun opensTheInputsATypedBackupCarriesAndOlderBackupsWithoutThem() {
        val withInputs = planning.replace(""""records":""", """"inputs":{"goalMonthly":"300"},"records":""")
        val inputs = JsonObject(mapOf("goalMonthly" to JsonPrimitive("300")))

        assertEquals(inputs, inputsOf(withInputs.toByteArray()))
        assertEquals(inputs, inputsOf(backupBytes(database, metadata, withInputs, null)))
        assertNull(inputsOf(planning.toByteArray()))
        assertNull(inputsOf(backupBytes(database, metadata, planning, null)))
        assertNotEquals(opened, opened.copy(planningInputs = inputs))
        assertNull(inputsOf(planning.replace(""""records":""", """"inputs":[1],"records":""").toByteArray()))
    }

    @Test
    fun opensSealedBudgetBackupsWithTheirPassphrase() {
        val sealed = backupBytes(database, metadata, planning, "correct horse")
        assertEquals(OpenedBackup.NeedsPassphrase, read(sealed, null))
        assertEquals(OpenedBackup.NeedsPassphrase, read(sealed, ""))
        assertEquals(OpenedBackup.WrongPassphrase, read(sealed, "wrong"))
        assertEquals(
            OpenedBackup.Rejected(BackupFileProblem.DAMAGED),
            read(sealed.copyOf(sealed.size - 1), "correct horse"),
        )
        val contents = read(sealed, "correct horse") as OpenedBackup.Contents
        assertEquals(opened, contents)
    }

    @Test
    fun opensActualExportsWithoutTandemExtras() {
        val zip =
            ZipArchive.write(
                mapOf(
                    "db.sqlite" to database,
                    "metadata.json" to """{"id":"My-Budget-1a2b","budgetName":"Mine"}""".toByteArray(),
                ),
            )
        val contents = read(zip, null) as OpenedBackup.Contents
        assertEquals("My-Budget-1a2b" to "Mine", contents.budgetId to contents.budgetName)
        assertNull(contents.exportedAt)
        val bare = read(ZipArchive.write(mapOf("db.sqlite" to database)), null)
        assertEquals(OpenedBackup.Contents(BACKUP, null, null, null, null, null, null, databaseSize = database.size.toLong()), bare)
    }

    @Test
    fun opensPlanningOnlyBackups() {
        val planningOnly = OpenedBackup.Contents(null, null, records, "b1", "Household", "2026-11-26", null)
        assertEquals(planningOnly, read(planning.toByteArray(), null))
        val sealed = PlanningBackupSeal.seal(planning, "passphrase1").toByteArray()
        assertEquals(OpenedBackup.NeedsPassphrase, read(sealed, null))
        assertEquals(OpenedBackup.WrongPassphrase, read(sealed, "nope"))
        assertEquals(planningOnly, read(sealed, "passphrase1"))
        val older = """{"format":"tandem-planning-backup","version":1,"budgetId":7,"records":[]}"""
        assertEquals(OpenedBackup.Contents(null, null, emptyList(), null, null, null, null), read(older.toByteArray(), null))
        val sealedOther = PlanningBackupSeal.seal("""{"format":"other"}""", "passphrase1").toByteArray()
        assertEquals(OpenedBackup.Rejected(BackupFileProblem.DAMAGED), read(sealedOther, "passphrase1"))
    }

    @Test
    fun rejectsFilesThatAreNotBackups() {
        val notABackup = OpenedBackup.Rejected(BackupFileProblem.NOT_A_BACKUP)
        assertEquals(notABackup, read(ByteArray(0), null))
        assertEquals(notABackup, read(byteArrayOf(0xC3.toByte(), 0x28), null))
        assertEquals(notABackup, read("""{"format":"other","records":[]}""".toByteArray(), null))
        assertEquals(notABackup, read("""{"format":"tandem-planning-backup","records":[{}]}""".toByteArray(), null))
        assertEquals(notABackup, read("not json".toByteArray(), null))
        assertEquals(notABackup, read(ZipArchive.write(mapOf("other.txt" to ByteArray(1))), null))
    }

    @Test
    fun rejectsDamagedZips() {
        val damaged = OpenedBackup.Rejected(BackupFileProblem.DAMAGED)
        val zip = backupBytes(database, metadata, planning, null)
        assertEquals(damaged, read(zip.copyOf(zip.size / 2), null))
        assertEquals(damaged, read(zip.copyOf().also { it[200] = (it[200] + 1).toByte() }, null))
        assertEquals(damaged, read(backupBytes(database, "not json", null, null), null))
        assertEquals(damaged, read(backupBytes(database, metadata, "[]", null), null))
    }

    @Test
    fun rejectsDatabasesThatAreNotSqlite() {
        val notSqlite = OpenedBackup.Rejected(BackupFileProblem.NOT_A_BUDGET_DATABASE)
        assertEquals(notSqlite, read(backupBytes(Random(1).nextBytes(4096), metadata, null, null), null))
        assertEquals(notSqlite, read(backupBytes(ByteArray(0), metadata, null, "correct horse"), "correct horse"))
    }

    @Test
    fun comparesContentsByValue() {
        assertFalse(opened.equals("x"))
        assertNotEquals(opened, opened.copy(backupPath = "other"))
        assertNotEquals(opened, opened.copy(databaseSize = 10))
        assertNotEquals(opened, opened.copy(metadataJson = null))
        assertNotEquals(opened, opened.copy(planningRecords = null))
        assertNotEquals(opened, opened.copy(budgetId = null))
        assertNotEquals(opened, opened.copy(budgetName = null))
        assertNotEquals(opened, opened.copy(createdOn = null))
        assertNotEquals(opened, opened.copy(exportedAt = null))
        assertEquals(opened.hashCode(), opened.copy().hashCode())
    }

    private fun assertDatabaseUnpacked(result: UnpackedDatabase) {
        val ready = result as UnpackedDatabase.Ready
        assertContentEquals(database, File(ready.path).readBytes())
        assertEquals(listOf(File(ready.path).name), scratch.list()?.toList())
        BackupArchive.discard(ready.path)
        BackupArchive.discard(null)
        assertEquals(emptyList(), scratch.list()?.toList())
    }

    @Test
    fun theDatabaseIsUnpackedOnlyWhenAskedForAndLeavesNothingElseBehind() {
        assertDatabaseUnpacked(unpacked(backupBytes(database, metadata, planning, null), null))
        assertDatabaseUnpacked(unpacked(backupBytes(database, metadata, planning, "correct horse"), "correct horse"))
    }

    @Test
    fun aDatabaseThatCantBeUnpackedIsReportedAndNothingIsLeft() {
        val plain = backupBytes(database, metadata, planning, null)
        val sealed = backupBytes(database, metadata, planning, "correct horse")
        val size = database.size.toLong()

        fun failed(problem: BackupFileProblem) = UnpackedDatabase.Failed(problem)

        fun unpack(
            bytes: ByteArray,
            passphrase: String? = null,
            memory: Long = Long.MAX_VALUE,
            free: Long = Long.MAX_VALUE,
        ) = BackupArchive.unpackDatabase(fileOf(bytes), passphrase, scratch.path, size, memory, free)

        assertEquals(failed(BackupFileProblem.NOT_ENOUGH_STORAGE), unpack(plain, free = size - 1))
        assertEquals(failed(BackupFileProblem.NOT_ENOUGH_STORAGE), unpack(sealed, "correct horse", free = size))
        // A file of the first version is one block, which has to fit in memory to be opened.
        val first = "TNDMBK01".toByteArray() + ByteArray(64)
        assertEquals(failed(BackupFileProblem.TOO_LARGE), unpack(first, "correct horse", memory = first.size * 4L - 1))
        assertEquals(failed(BackupFileProblem.DAMAGED), unpack(sealed, "wrong"))
        assertEquals(failed(BackupFileProblem.DAMAGED), unpack(sealed, null))
        assertEquals(failed(BackupFileProblem.DAMAGED), unpack(plain.copyOf(plain.size / 2)))
        assertEquals(
            failed(BackupFileProblem.NOT_A_BACKUP),
            BackupArchive.unpackDatabase(File(scratch, "gone").path, null, scratch.path, size),
        )
        assertEquals(failed(BackupFileProblem.NOT_A_BACKUP), unpack(ZipArchive.write(mapOf("other.txt" to ByteArray(1)))))
        assertEquals(emptyList(), scratch.list()?.toList())
    }

    @Test
    fun aBackupIsOpenedFromItsFileAndAnythingTooBigForMemoryOrItsCapIsRefusedBeforeItIsRead() {
        val sealed = File(input, "picked.tandembackup").also { it.writeBytes(backupBytes(database, metadata, planning, "pw")) }
        val tooLarge = OpenedBackup.Rejected(BackupFileProblem.TOO_LARGE)
        val first = File(input, "older.tandembackup").also { it.writeBytes("TNDMBK01".toByteArray() + ByteArray(64)) }
        assertEquals(tooLarge, BackupArchive.openFile(first.path, "pw", scratch.path, memory = first.length() * 4 - 1))
        assertTrue(BackupArchive.openFile(sealed.path, "pw", scratch.path, memory = 1L) is OpenedBackup.Contents)
        assertEquals(OpenedBackup.NeedsPassphrase, BackupArchive.openFile(sealed.path, null, scratch.path, memory = 1L))
        val text = File(input, "plan.json").also { it.writeBytes(ByteArray((8 shl 20) + 1) { ' '.code.toByte() }) }
        assertEquals(tooLarge, BackupArchive.openFile(text.path, null, scratch.path, memory = 1L))
        assertEquals(
            OpenedBackup.Rejected(BackupFileProblem.NOT_A_BACKUP),
            BackupArchive.openFile(File(scratch, "gone").path, null, scratch.path),
        )
        assertEquals(emptyList(), scratch.list()?.toList())
    }

    @Test
    fun aZipClaimingMoreThanTheLimitIsTooLargeToOpenOrUnpackAndAMissingFileIsAnIoFailure() {
        val zip = backupBytes(database, metadata, planning, null)
        val signature = byteArrayOf(0x50, 0x4b, 1, 2)
        val central = zip.indices.first { zip.copyOfRange(it, it + 4).contentEquals(signature) }
        zip[central + 27] = 0x50
        assertEquals(OpenedBackup.Rejected(BackupFileProblem.TOO_LARGE), read(zip, null))
        val unpacked = BackupArchive.unpackDatabase(fileOf(zip), null, scratch.path, 1L)
        assertEquals(UnpackedDatabase.Failed(BackupFileProblem.TOO_LARGE), unpacked)
        val gone = Path(File(input, "gone.zip").path)
        assertEquals(OpenedBackup.Rejected(BackupFileProblem.DAMAGED), BackupZip.open(gone, gone.toString(), scratch.path))
        assertEquals(emptyList(), scratch.list()?.toList())
    }

    @Test
    fun aBackupWhoseTextEntryIsHugeIsTooLarge() {
        val zip = ZipArchive.write(mapOf("db.sqlite" to database, "metadata.json" to ByteArray(9 shl 20)))
        assertEquals(OpenedBackup.Rejected(BackupFileProblem.TOO_LARGE), read(zip, null))
    }

    @Test
    fun aFailureReadingOrWritingIsStorageOnlyWhenTheStorageIsReallyShort() {
        assertEquals(BackupFileProblem.NOT_ENOUGH_STORAGE, ioProblem(scratch.path, free = 1L))
        assertEquals(BackupFileProblem.DAMAGED, ioProblem(scratch.path, free = Long.MAX_VALUE))

        val blocker = File(scratch, "blocker").also { it.writeText("x") }
        val under = File(blocker, "inside").path
        val zip = backupBytes(database, metadata, planning, null)
        val sealed = backupBytes(database, metadata, planning, "pw")
        assertEquals(OpenedBackup.Rejected(BackupFileProblem.DAMAGED), BackupArchive.openFile(fileOf(sealed), "pw", under))
        assertEquals(UnpackedDatabase.Failed(BackupFileProblem.DAMAGED), BackupArchive.unpackDatabase(fileOf(zip), null, under, 1L))
        assertEquals(UnpackedDatabase.Failed(BackupFileProblem.DAMAGED), BackupArchive.unpackDatabase(fileOf(sealed), "pw", under, 1L))
        assertEquals(
            OpenedBackup.Rejected(BackupFileProblem.NOT_ENOUGH_STORAGE),
            withScratchFile(zip, scratch.path, "x", ::rejected, free = zip.size - 1L) { error("not reached") },
        )
        assertEquals(listOf("blocker"), scratch.list()?.toList())
    }

    @Test
    fun anOpenFileLeavesNoDatabaseOnDiskAndTheZipIsOnlyRead() {
        val zip = fileOf(backupBytes(database, metadata, planning, null))
        val contents = BackupArchive.openFile(zip, null, scratch.path) as OpenedBackup.Contents
        assertEquals(zip, contents.backupPath)
        assertTrue(contents.hasDatabase)
        assertFalse(OpenedBackup.Contents(null, null, null, null, null, null, null).hasDatabase)
        assertEquals(emptyList(), scratch.list()?.toList())
    }

    @Test
    fun discardingAFileThatCantBeDeletedLeavesItAlone() {
        val folder = File(scratch, "folder").also { it.mkdirs() }
        File(folder, "inside").writeText("x")
        BackupArchive.discard(folder.path)
        assertTrue(File(folder, "inside").exists())
    }

    @Test
    fun theFreeStorageOfAFolderThatDoesntExistYetIsThatOfItsParent() {
        assertTrue(freeStorageBytes(File(scratch, "a/b/c").path) > 0L)
        assertTrue(freeStorageBytes(scratch.path) > 0L)
    }

    private fun sqliteDatabase(): ByteArray {
        val file = createTempFile(suffix = ".sqlite").toFile()
        try {
            BundledSQLiteDriver().open(file.path).use { connection ->
                connection.execSQL("CREATE TABLE accounts (id TEXT PRIMARY KEY, name TEXT)")
                connection.execSQL("INSERT INTO accounts VALUES ('a1', 'Checking')")
            }
            return file.readBytes()
        } finally {
            file.delete()
        }
    }

    private companion object {
        const val BACKUP = "backup"
    }
}
