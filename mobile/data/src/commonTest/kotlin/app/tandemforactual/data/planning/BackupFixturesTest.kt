package app.tandemforactual.data.planning

import app.tandemforactual.data.inbox.toHex
import dev.whyoleg.cryptography.BinarySize
import dev.whyoleg.cryptography.CryptographyProvider
import dev.whyoleg.cryptography.DelicateCryptographyApi
import dev.whyoleg.cryptography.algorithms.AES
import dev.whyoleg.cryptography.algorithms.PBKDF2
import dev.whyoleg.cryptography.algorithms.SHA512
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlin.uuid.Uuid
import kotlinx.io.buffered
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem
import kotlinx.io.files.SystemTemporaryDirectory
import kotlinx.io.readByteArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** Made up, and the same text as in make-backup-fixtures.py. */
private const val FIXTURE_PASSPHRASE = "Pässwörd-é-東京 (synthetic)"

/**
 * Backups written outside Tandem's code must open on every platform that runs these tests (the JVM and the iOS
 * simulator), and the platform's own crypto must give the bytes the format fixes.
 */
@OptIn(ExperimentalEncodingApi::class, DelicateCryptographyApi::class)
class BackupFixturesTest {
    private fun nameOf(body: JsonObject) = (body.getValue("name") as JsonPrimitive).content

    private fun bytes(text: String) = Base64.decode(text)

    private val scratch = Path(SystemTemporaryDirectory, "backup-fixtures-${Uuid.random()}")

    @AfterTest
    fun cleanUp() {
        if (!SystemFileSystem.exists(scratch)) return
        SystemFileSystem.list(scratch).forEach { SystemFileSystem.delete(it) }
        SystemFileSystem.delete(scratch)
    }

    private fun fileOf(content: ByteArray): String {
        SystemFileSystem.createDirectories(scratch)
        val file = Path(scratch, "picked-${Uuid.random()}")
        SystemFileSystem.sink(file).buffered().use { it.write(content) }
        return file.toString()
    }

    private fun open(
        content: ByteArray,
        passphrase: String?,
    ) = BackupArchive.openFile(fileOf(content), passphrase, scratch.toString())

    private fun contents(
        file: String,
        passphrase: String? = null,
    ) = assertIs<OpenedBackup.Contents>(open(bytes(file), passphrase))

    private fun sameContents(opened: OpenedBackup.Contents) = opened.copy(backupPath = null)

    /** The database a backup holds, unpacked to a file and read back. */
    private fun databaseOf(
        content: ByteArray,
        passphrase: String? = null,
    ): ByteArray {
        val opened = assertIs<OpenedBackup.Contents>(open(content, passphrase))
        val path = checkNotNull(opened.backupPath)
        val unpacked = BackupArchive.unpackDatabase(path, passphrase, scratch.toString(), opened.databaseSize)
        assertIs<UnpackedDatabase.Ready>(unpacked)
        return SystemFileSystem.source(Path(unpacked.path)).buffered().use { it.readByteArray() }
    }

    @Test
    fun aPlainZipFromAnotherWriterOpensWithItsPlansAndNonAsciiNames() {
        val opened = contents(BackupFixtures.PLAIN_ZIP)

        assertEquals("Café Budget", opened.budgetName)
        assertEquals("fixture-budget", opened.budgetId)
        assertEquals(1_766_534_400_000L, opened.exportedAt)
        assertEquals(listOf("planning.goal", "planning.debt", "profile.settings"), opened.planningRecords?.map { it.second })
        val goalAndDebt = checkNotNull(opened.planningRecords).take(2)
        val names = goalAndDebt.map { record -> nameOf(record.third) }
        assertEquals(listOf("Réserve d’urgence", "Prêt étudiant"), names)
        val database = databaseOf(bytes(BackupFixtures.PLAIN_ZIP)).decodeToString()
        assertTrue(database.startsWith("SQLite format 3"))
        assertTrue(database.contains("東京ストア"))
    }

    @Test
    fun aSealedBackupOpensOnlyWithItsPassphraseAndEqualsThePlainOne() {
        assertEquals(OpenedBackup.NeedsPassphrase, open(bytes(BackupFixtures.SEALED), null))
        assertEquals(OpenedBackup.WrongPassphrase, open(bytes(BackupFixtures.SEALED), "wrong passphrase"))

        assertEquals(
            sameContents(contents(BackupFixtures.PLAIN_ZIP)),
            sameContents(contents(BackupFixtures.SEALED, FIXTURE_PASSPHRASE)),
        )
        assertContentEquals(
            databaseOf(bytes(BackupFixtures.PLAIN_ZIP)),
            databaseOf(bytes(BackupFixtures.SEALED), FIXTURE_PASSPHRASE),
        )
    }

    /** Holds the format still: writer and reader changed together would pass every other test. */
    @Test
    fun aChunkedBackupMadeOutsideTheAppOpens() {
        assertEquals(
            sameContents(contents(BackupFixtures.PLAIN_ZIP)),
            sameContents(contents(BackupFixtures.SEALED_CHUNKED, FIXTURE_PASSPHRASE)),
        )
        assertContentEquals(
            databaseOf(bytes(BackupFixtures.PLAIN_ZIP)),
            databaseOf(bytes(BackupFixtures.SEALED_CHUNKED), FIXTURE_PASSPHRASE),
        )
    }

    @Test
    fun aSealedBackupOfAnEndToEndEncryptedBudgetKeepsItsKeyDetails() {
        val opened = contents(BackupFixtures.SEALED_E2E, FIXTURE_PASSPHRASE)

        assertEquals("Encrypted 東京 Budget", opened.budgetName)
        assertTrue(checkNotNull(opened.metadataJson).contains("fixture-key-id"))
    }

    @Test
    fun thePlatformsCryptoGivesTheBytesTheFormatFixes() {
        val provider = CryptographyProvider.Default
        val key =
            provider
                .get(PBKDF2)
                .secretDerivation(SHA512, 210_000, with(BinarySize) { 32.bytes }, ByteArray(16) { it.toByte() })
                .deriveSecretToByteArrayBlocking(FIXTURE_PASSPHRASE.encodeToByteArray())
        val cipher =
            provider
                .get(AES.GCM)
                .keyDecoder()
                .decodeFromByteArrayBlocking(AES.Key.Format.RAW, key)
                .cipher()
        val iv = ByteArray(12) { (it + 100).toByte() }

        val plaintext = "synthetic plaintext é".encodeToByteArray()
        val sealed = cipher.encryptWithIvBlocking(iv, plaintext, "tandem-budget-backup/v1".encodeToByteArray())

        assertEquals(BackupFixtures.GCM_CIPHERTEXT_HEX, sealed.toHex())
    }

    @Test
    fun aBackupWrittenHereOpensHereWithTheSamePlans() {
        val source = contents(BackupFixtures.PLAIN_ZIP)
        val sourceDatabase = databaseOf(bytes(BackupFixtures.PLAIN_ZIP))
        val written =
            backupBytes(
                sourceDatabase,
                checkNotNull(source.metadataJson),
                """{"format":"tandem-planning-backup","budgetId":"b","budgetName":"é","createdOn":"2026-12-01","records":[]}""",
                FIXTURE_PASSPHRASE,
            )

        assertTrue(BudgetBackupFile.isSealed(written))
        assertIs<OpenedBackup.Contents>(open(written, FIXTURE_PASSPHRASE))
        assertContentEquals(sourceDatabase, databaseOf(written, FIXTURE_PASSPHRASE))
    }

    @Test
    fun aPassphraseOpensTheBackupWhicheverWayItsAccentsAreComposed() {
        val composed = "caf\u00e9"
        val decomposed = "cafe\u0301"
        val backup = backupBytes(databaseOf(bytes(BackupFixtures.PLAIN_ZIP)), "{}", null, composed)
        val planning = PlanningBackupSeal.seal("""{"format":"tandem-planning-backup","records":[]}""", decomposed)

        assertIs<OpenedBackup.Contents>(open(backup, composed))
        assertIs<OpenedBackup.Contents>(open(backup, decomposed))
        assertTrue(PlanningBackupSeal.open(planning, composed) != null)
        assertTrue(PlanningBackupSeal.open(planning, decomposed) != null)
        assertEquals(OpenedBackup.WrongPassphrase, open(backup, "cafe"))
    }
}
