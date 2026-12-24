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
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

class BackupArchiveTest {
    private val scratch = createTempDirectory("backup-archive").toFile()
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
            DATABASE,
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
    }

    private fun read(
        bytes: ByteArray,
        passphrase: String?,
    ): OpenedBackup = settled(BackupArchive.open(bytes, passphrase, scratch.path))

    /** The database file the backup left, checked and deleted, standing as [DATABASE] in the result. */
    private fun settled(result: OpenedBackup): OpenedBackup {
        if (result !is OpenedBackup.Contents || result.databasePath == null) {
            assertEquals(emptyList(), scratch.list()?.toList())
            return result
        }
        assertContentEquals(database, File(result.databasePath!!).readBytes())
        assertEquals(listOf(File(result.databasePath!!).name), scratch.list()?.toList())
        result.discard()
        assertEquals(emptyList(), scratch.list()?.toList())
        return result.copy(databasePath = DATABASE)
    }

    @Test
    fun opensPlainBudgetBackups() {
        assertEquals(opened, read(BudgetBackupFile.build(database, metadata, planning, null), null))
        val budgetOnly = read(BudgetBackupFile.build(database, metadata, null, null), "ignored")
        assertEquals(opened.copy(planningRecords = null, createdOn = null), budgetOnly)
    }

    private fun inputsOf(bytes: ByteArray) = (read(bytes, null) as OpenedBackup.Contents).planningInputs

    @Test
    fun opensTheInputsATypedBackupCarriesAndOlderBackupsWithoutThem() {
        val withInputs = planning.replace(""""records":""", """"inputs":{"goalMonthly":"300"},"records":""")
        val inputs = JsonObject(mapOf("goalMonthly" to JsonPrimitive("300")))

        assertEquals(inputs, inputsOf(withInputs.toByteArray()))
        assertEquals(inputs, inputsOf(BudgetBackupFile.build(database, metadata, withInputs, null)))
        assertNull(inputsOf(planning.toByteArray()))
        assertNull(inputsOf(BudgetBackupFile.build(database, metadata, planning, null)))
        assertNotEquals(opened, opened.copy(planningInputs = inputs))
        assertNull(inputsOf(planning.replace(""""records":""", """"inputs":[1],"records":""").toByteArray()))
    }

    @Test
    fun opensSealedBudgetBackupsWithTheirPassphrase() {
        val sealed = BudgetBackupFile.build(database, metadata, planning, "correct horse")
        assertEquals(OpenedBackup.NeedsPassphrase, read(sealed, null))
        assertEquals(OpenedBackup.NeedsPassphrase, read(sealed, ""))
        assertEquals(OpenedBackup.WrongPassphrase, read(sealed, "wrong"))
        assertEquals(OpenedBackup.WrongPassphrase, read(sealed.copyOf(sealed.size - 1), "correct horse"))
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
        assertEquals(OpenedBackup.Contents(DATABASE, null, null, null, null, null, null, databaseSize = database.size.toLong()), bare)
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
        val zip = BudgetBackupFile.build(database, metadata, planning, null)
        assertEquals(damaged, read(zip.copyOf(zip.size / 2), null))
        assertEquals(damaged, read(zip.copyOf().also { it[200] = (it[200] + 1).toByte() }, null))
        assertEquals(damaged, read(BudgetBackupFile.build(database, "not json", null, null), null))
        assertEquals(damaged, read(BudgetBackupFile.build(database, metadata, "[]", null), null))
    }

    @Test
    fun rejectsDatabasesThatAreNotSqlite() {
        val notSqlite = OpenedBackup.Rejected(BackupFileProblem.NOT_A_BUDGET_DATABASE)
        assertEquals(notSqlite, read(BudgetBackupFile.build(Random(1).nextBytes(4096), metadata, null, null), null))
        assertEquals(notSqlite, read(BudgetBackupFile.build(ByteArray(0), metadata, null, "correct horse"), "correct horse"))
    }

    @Test
    fun comparesContentsByValue() {
        assertFalse(opened.equals("x"))
        assertNotEquals(opened, opened.copy(databasePath = "other"))
        assertNotEquals(opened, opened.copy(databaseSize = 10))
        assertNotEquals(opened, opened.copy(metadataJson = null))
        assertNotEquals(opened, opened.copy(planningRecords = null))
        assertNotEquals(opened, opened.copy(budgetId = null))
        assertNotEquals(opened, opened.copy(budgetName = null))
        assertNotEquals(opened, opened.copy(createdOn = null))
        assertNotEquals(opened, opened.copy(exportedAt = null))
        assertEquals(opened.hashCode(), opened.copy().hashCode())
    }

    @Test
    fun unpacksAPlainBackupFileStraightToAFileAndAnythingTooBigForMemoryIsRefusedBeforeItIsRead() {
        val zip = File(scratch, "picked.zip").also { it.writeBytes(BudgetBackupFile.build(database, metadata, planning, null)) }
        val contents = BackupArchive.openFile(zip.path, null, scratch.path, memory = 1L) as OpenedBackup.Contents
        assertEquals(database.size.toLong(), contents.databaseSize)
        assertContentEquals(database, File(contents.databasePath!!).readBytes())
        contents.discard()
        assertEquals(listOf("picked.zip"), scratch.list()?.toList())

        val sealed = File(scratch, "picked.tandembackup").also { it.writeBytes(BudgetBackupFile.build(database, metadata, planning, "pw")) }
        val tooLarge = OpenedBackup.Rejected(BackupFileProblem.TOO_LARGE)
        assertEquals(tooLarge, BackupArchive.openFile(sealed.path, "pw", scratch.path, memory = sealed.length() * 4 - 1))
        assertEquals(OpenedBackup.NeedsPassphrase, BackupArchive.openFile(sealed.path, null, scratch.path, memory = 1L))
        val text = File(scratch, "plan.json").also { it.writeText(planning) }
        assertEquals(tooLarge, BackupArchive.openFile(text.path, null, scratch.path, memory = text.length() * 4 - 1))
        assertEquals(
            OpenedBackup.Rejected(BackupFileProblem.NOT_A_BACKUP),
            BackupArchive.openFile(File(scratch, "gone").path, null, scratch.path),
        )
        assertEquals(setOf("picked.zip", "picked.tandembackup", "plan.json"), scratch.list()?.toSet())
    }

    @Test
    fun aBackupWhoseTextEntryIsHugeIsTooLargeAndLeavesNothingBehind() {
        val zip = ZipArchive.write(mapOf("db.sqlite" to database, "metadata.json" to ByteArray(33 shl 20)))
        assertEquals(OpenedBackup.Rejected(BackupFileProblem.TOO_LARGE), read(zip, null))
    }

    @Test
    fun aDiskThatCantTakeTheBackupIsReportedAsNotEnoughStorage() {
        val notEnough = OpenedBackup.Rejected(BackupFileProblem.NOT_ENOUGH_STORAGE)
        val blocker = File(scratch, "blocker").also { it.writeText("x") }
        val under = File(blocker, "inside").path
        val zip = BudgetBackupFile.build(database, metadata, planning, null)
        assertEquals(notEnough, BackupArchive.open(zip, null, under))
        assertEquals(notEnough, BackupArchive.open(BudgetBackupFile.build(database, metadata, planning, "pw"), "pw", under))
        val planningFile = File(scratch, "plain.zip").also { it.writeBytes(zip) }
        assertEquals(notEnough, BackupArchive.openFile(planningFile.path, null, under))
        val sealedFile = File(scratch, "sealed").also { it.writeBytes(BudgetBackupFile.build(database, metadata, planning, "pw")) }
        assertEquals(notEnough, BackupArchive.openFile(sealedFile.path, "pw", under))
        assertEquals(notEnough, withScratchFile(zip, scratch.path, "x", free = zip.size - 1L) { error("not reached") })
        assertEquals(setOf("blocker", "plain.zip", "sealed"), scratch.list()?.toSet())
    }

    @Test
    fun discardingNeedsNoFileAndAFileThatCantBeDeletedIsLeftAlone() {
        OpenedBackup.Contents(null, null, null, null, null, null, null).discard()
        val folder = File(scratch, "folder").also { it.mkdirs() }
        File(folder, "inside").writeText("x")
        OpenedBackup.Contents(folder.path, null, null, null, null, null, null).discard()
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
        const val DATABASE = "database"
    }
}
