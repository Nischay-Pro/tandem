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
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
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

    private fun contents(
        file: String,
        passphrase: String? = null,
    ) = assertIs<OpenedBackup.Contents>(BackupArchive.open(bytes(file), passphrase))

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
        assertTrue(checkNotNull(opened.database).decodeToString().startsWith("SQLite format 3"))
        assertTrue(checkNotNull(opened.database).decodeToString().contains("東京ストア"))
    }

    @Test
    fun aSealedBackupOpensOnlyWithItsPassphraseAndEqualsThePlainOne() {
        assertEquals(OpenedBackup.NeedsPassphrase, BackupArchive.open(bytes(BackupFixtures.SEALED), null))
        assertEquals(OpenedBackup.WrongPassphrase, BackupArchive.open(bytes(BackupFixtures.SEALED), "wrong passphrase"))

        assertEquals(contents(BackupFixtures.PLAIN_ZIP), contents(BackupFixtures.SEALED, FIXTURE_PASSPHRASE))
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
        val written =
            BudgetBackupFile.build(
                checkNotNull(source.database),
                checkNotNull(source.metadataJson),
                """{"format":"tandem-planning-backup","budgetId":"b","budgetName":"é","createdOn":"2026-12-01","records":[]}""",
                FIXTURE_PASSPHRASE,
            )

        assertTrue(BudgetBackupFile.isSealed(written))
        val reopened = assertIs<OpenedBackup.Contents>(BackupArchive.open(written, FIXTURE_PASSPHRASE))
        assertContentEquals(source.database, reopened.database)
    }

    @Test
    fun aPassphraseOpensTheBackupWhicheverWayItsAccentsAreComposed() {
        val composed = "caf\u00e9"
        val decomposed = "cafe\u0301"
        val backup = BudgetBackupFile.build(checkNotNull(contents(BackupFixtures.PLAIN_ZIP).database), "{}", null, composed)
        val planning = PlanningBackupSeal.seal("""{"format":"tandem-planning-backup","records":[]}""", decomposed)

        assertIs<OpenedBackup.Contents>(BackupArchive.open(backup, composed))
        assertIs<OpenedBackup.Contents>(BackupArchive.open(backup, decomposed))
        assertTrue(PlanningBackupSeal.open(planning, composed) != null)
        assertTrue(PlanningBackupSeal.open(planning, decomposed) != null)
        assertEquals(OpenedBackup.WrongPassphrase, BackupArchive.open(backup, "cafe"))
    }
}
