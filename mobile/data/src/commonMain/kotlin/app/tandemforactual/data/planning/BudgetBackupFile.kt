package app.tandemforactual.data.planning

import app.tandemforactual.data.actual.ZipArchive
import app.tandemforactual.data.actual.memoryForBudgetFiles
import app.tandemforactual.data.actual.unlessOutOfMemory
import dev.whyoleg.cryptography.BinarySize
import dev.whyoleg.cryptography.CryptographyProvider
import dev.whyoleg.cryptography.algorithms.PBKDF2
import dev.whyoleg.cryptography.algorithms.SHA512
import dev.whyoleg.cryptography.random.CryptographyRandom

/**
 * A whole-budget backup: a zip holding Actual's `db.sqlite` and `metadata.json`, which Actual can import as is, plus
 * Tandem's planning records and receipt photos. Without a passphrase it stays a plain zip; with one the zip is sealed as
 * [BackupSeal] describes.
 */
object BudgetBackupFile {
    const val DATABASE = "db.sqlite"
    const val METADATA = "metadata.json"
    const val PLANNING = "tandem-planning.json"
    private val FIRST_MAGIC = "TNDMBK01".encodeToByteArray()
    private const val IDENTITY = "tandem-budget-backup/v1"
    private const val SALT_BYTES = 16
    private const val IV_BYTES = 12
    private const val END_BYTES = 22
    private const val TEXT_COPIES = 3
    private const val SPARE_BYTES = 4L shl 20
    internal const val ITERATIONS = 210_000

    // Apart from what is written, so raising that never turns an older backup away.
    internal const val MIN_ITERATIONS = 210_000
    internal const val MAX_ITERATIONS = ITERATIONS * 5
    private const val BYTE_MASK = 0xFF

    /** The entry a receipt photo is kept in, next to its record in the planning text. */
    const val PHOTO_FOLDER = "receipts/"

    /**
     * The backup of a budget, or null when the heap has no room for the budget itself. [memory] limits only the photos,
     * which go in newest first, one at a time; the rest are left out and counted.
     */
    suspend fun build(
        database: ByteArray,
        metadataJson: String,
        planningJson: String?,
        passphrase: String?,
        photos: List<BackupPhoto> = emptyList(),
        memory: Long = memoryForBudgetFiles(),
    ): BuiltBackup? {
        require(passphrase == null || passphrase.isNotEmpty()) { "An empty passphrase can't seal a backup." }
        val texts =
            listOfNotNull(
                METADATA to metadataJson.encodeToByteArray(),
                planningJson?.let { PLANNING to it.encodeToByteArray() },
            )
        val entries = listOf(DATABASE to database) + texts
        var size = entries.sumOf { ZipArchive.storedSize(it.first, it.second.size).toLong() }
        // The database is held while the file is made, and text is held a few times over while it is turned into one.
        var room = memory - database.size - size - texts.sumOf { it.second.size.toLong() * TEXT_COPIES } - SPARE_BYTES
        val fitting =
            photos.sortedByDescending { it.addedAt }.takeWhile { photo ->
                room -= ZipArchive.storedSize(photo.entry, photo.size)
                room >= 0
            }
        size += fitting.sumOf { ZipArchive.storedSize(it.entry, it.size).toLong() } + END_BYTES
        val plain = size.toInt()
        val out =
            unlessOutOfMemory { ZipArchive.ByteSink(if (passphrase == null) plain else BackupSeal.sealedSize(plain)) }
                ?: return null
        val sealer = passphrase?.let { BackupSeal.Writer(it, out::bytes) }
        val zip = ZipArchive.Writer(if (sealer == null) out::bytes else sealer::write)
        entries.forEach { (name, data) -> zip.entry(name, data) }
        val included = mutableListOf<String>()
        fitting.forEach { photo ->
            photo.load()?.let {
                zip.entry(photo.entry, it)
                included += photo.id
            }
        }
        zip.finish()
        sealer?.finish()
        return BuiltBackup(out.toByteArray(), included, photos.size - included.size)
    }

    fun isSealed(bytes: ByteArray): Boolean =
        bytes.size > BackupSeal.MAGIC.size && bytes.copyOfRange(0, BackupSeal.PREFIX.size).contentEquals(BackupSeal.PREFIX)

    /** Whether the sealed file starting with [header] is the first version, which is one block and read whole. */
    internal fun isFirstVersion(header: ByteArray): Boolean = startsWith(header, FIRST_MAGIC)

    internal fun isCurrentVersion(header: ByteArray): Boolean = startsWith(header, BackupSeal.MAGIC)

    private fun startsWith(
        bytes: ByteArray,
        prefix: ByteArray,
    ): Boolean = bytes.size >= prefix.size && bytes.copyOfRange(0, prefix.size).contentEquals(prefix)

    /** The zip inside a sealed backup, or null when [passphrase] is wrong in every spelling or the file is damaged. */
    internal fun unseal(
        bytes: ByteArray,
        passphrase: String,
    ): ByteArray? = passphraseSpellings(passphrase).firstNotNullOfOrNull { unsealWith(bytes, it) }

    private fun unsealWith(
        bytes: ByteArray,
        passphrase: String,
    ): ByteArray? =
        runCatching {
            var at = FIRST_MAGIC.size
            val iterations = readInt(bytes, at).also { at += Int.SIZE_BYTES }
            require(iterations in MIN_ITERATIONS..MAX_ITERATIONS)
            val salt = bytes.copyOfRange(at, at + SALT_BYTES).also { at += SALT_BYTES }
            val iv = bytes.copyOfRange(at, at + IV_BYTES).also { at += IV_BYTES }
            PlanningCipher(key(passphrase, salt, iterations)).open(iv, bytes.copyOfRange(at, bytes.size), IDENTITY)
        }.getOrNull()

    internal fun newSalt(size: Int): ByteArray = CryptographyRandom.nextBytes(size)

    internal fun intBytes(value: Int) = ByteArray(Int.SIZE_BYTES) { (value shr ((Int.SIZE_BYTES - 1 - it) * Byte.SIZE_BITS)).toByte() }

    private fun readInt(
        bytes: ByteArray,
        at: Int,
    ): Int = (0 until Int.SIZE_BYTES).fold(0) { total, i -> (total shl Byte.SIZE_BITS) or (bytes[at + i].toInt() and BYTE_MASK) }

    internal fun key(
        passphrase: String,
        salt: ByteArray,
        iterations: Int,
    ): ByteArray =
        CryptographyProvider.Default
            .get(PBKDF2)
            .secretDerivation(SHA512, iterations, with(BinarySize) { PlanningCipher.KEY_BYTES.bytes }, salt)
            .deriveSecretToByteArrayBlocking(passphrase.encodeToByteArray())
}
