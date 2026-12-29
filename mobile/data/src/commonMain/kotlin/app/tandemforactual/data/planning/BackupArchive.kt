package app.tandemforactual.data.planning

import app.tandemforactual.data.actual.freeStorageBytes
import app.tandemforactual.data.actual.memoryForBudgetFiles
import kotlinx.io.buffered
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem
import kotlinx.io.readByteArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** Why a file couldn't be opened as a backup. */
enum class BackupFileProblem {
    NOT_A_BACKUP,
    DAMAGED,
    NOT_A_BUDGET_DATABASE,
    TOO_LARGE,
    NOT_ENOUGH_STORAGE,
}

/** The budget database [BackupArchive.unpackDatabase] unpacked to a file at [Ready.path], or why it couldn't. */
sealed interface UnpackedDatabase {
    data class Ready(
        val path: String,
    ) : UnpackedDatabase

    data class Failed(
        val problem: BackupFileProblem,
    ) : UnpackedDatabase
}

sealed interface OpenedBackup {
    companion object {
        /** Set in a backup's metadata when restoring its budget takes the budget's password. */
        const val ENCRYPTED_BUDGET = "budgetEncrypted"
    }

    /**
     * A readable backup. A budget backup is the file at [backupPath], from which [BackupArchive.unpackDatabase] later
     * unpacks the [databaseSize]-byte budget database; it is null for a planning-only backup. [planningRecords] is null
     * when the backup carries no planning records. [exportedAt] is the epoch millis written into a budget backup's
     * metadata.
     */
    data class Contents(
        val backupPath: String?,
        val metadataJson: String?,
        val planningRecords: List<Triple<String, String, JsonObject>>?,
        val budgetId: String?,
        val budgetName: String?,
        val createdOn: String?,
        val exportedAt: Long?,
        val planningInputs: JsonObject? = null,
        val databaseSize: Long = 0L,
    ) : OpenedBackup {
        val hasDatabase: Boolean get() = backupPath != null
        val budgetEncrypted: Boolean
            get() = metadataJson?.let(BackupPlanningFile::jsonObject)?.get(ENCRYPTED_BUDGET) == JsonPrimitive(true)
    }

    data object NeedsPassphrase : OpenedBackup

    data object WrongPassphrase : OpenedBackup

    data class Rejected(
        val problem: BackupFileProblem,
    ) : OpenedBackup
}

/**
 * Opens a file picked for restoring: a whole-budget backup (a plain zip such as Actual's export, or one sealed as a
 * `.tandembackup`) or a planning backup (JSON, plain or sealed). The bytes are untrusted, so the zip is read with its
 * size limits and checksums, and the database must be SQLite. A plain zip is unpacked straight to a file in
 * [scratchDirectory]; a sealed file or a planning file is read whole, only when the memory for it is there.
 */
object BackupArchive {
    const val PLANNING_FORMAT = "tandem-planning-backup"
    const val INPUTS_FIELD = "inputs"
    private const val HEADER_BYTES = 16L
    private const val MEMORY_COPIES = 4L
    private val ZIP_SIGNATURE = "PK".encodeToByteArray()

    /**
     * Opens the backup file at [path], reading only its metadata and planning text: a budget's database stays in the
     * file until [unpackDatabase] needs it, so a sealed backup never lies unprotected on disk while it's being looked at.
     */
    fun openFile(
        path: String,
        passphrase: String?,
        scratchDirectory: String,
        memory: Long = memoryForBudgetFiles(),
    ): OpenedBackup {
        val file = Path(path)
        val size = SystemFileSystem.metadataOrNull(file)?.size ?: return rejected(BackupFileProblem.NOT_A_BACKUP)
        val header = SystemFileSystem.source(file).buffered().use { it.readByteArray(minOf(size, HEADER_BYTES).toInt()) }
        return when {
            BudgetBackupFile.isSealed(header) -> openSealedZip(file, size, passphrase, scratchDirectory, memory)
            startsWith(header, ZIP_SIGNATURE) -> BackupZip.open(file, path, scratchDirectory)
            size > MAX_TEXT_BACKUP_BYTES -> rejected(BackupFileProblem.TOO_LARGE)
            else -> BackupPlanningFile.open(SystemFileSystem.source(file).buffered().use { it.readByteArray() }, passphrase)
        }
    }

    /** Unpacks the budget database of the backup at [path] (opened with [passphrase] if sealed) to a new file in [scratchDirectory]. */
    fun unpackDatabase(
        path: String,
        passphrase: String?,
        scratchDirectory: String,
        databaseSize: Long,
        memory: Long = memoryForBudgetFiles(),
        free: Long = freeStorageBytes(scratchDirectory),
    ): UnpackedDatabase {
        val file = Path(path)
        val size = SystemFileSystem.metadataOrNull(file)?.size ?: return UnpackedDatabase.Failed(BackupFileProblem.NOT_A_BACKUP)
        val header = SystemFileSystem.source(file).buffered().use { it.readByteArray(minOf(size, HEADER_BYTES).toInt()) }
        return when {
            free < databaseSize -> UnpackedDatabase.Failed(BackupFileProblem.NOT_ENOUGH_STORAGE)
            BudgetBackupFile.isSealed(header) -> unpackSealed(file, size, passphrase, scratchDirectory, memory, free)
            else -> BackupZip.unpack(file, scratchDirectory)
        }
    }

    /** Deletes a backup file or database file this made, whenever it's done with. */
    fun discard(path: String?) = deleteQuietly(path)

    private fun openSealedZip(
        file: Path,
        size: Long,
        passphrase: String?,
        scratchDirectory: String,
        memory: Long,
    ): OpenedBackup {
        if (passphrase.isNullOrEmpty()) return OpenedBackup.NeedsPassphrase
        if (size * MEMORY_COPIES > memory) return rejected(BackupFileProblem.TOO_LARGE)
        val sealed = SystemFileSystem.source(file).buffered().use { it.readByteArray() }
        val zip = BudgetBackupFile.unseal(sealed, passphrase) ?: return OpenedBackup.WrongPassphrase
        return withScratchFile(zip, scratchDirectory, "unsealed", ::rejected) { BackupZip.open(it, file.toString(), scratchDirectory) }
    }

    private fun unpackSealed(
        file: Path,
        size: Long,
        passphrase: String?,
        scratchDirectory: String,
        memory: Long,
        free: Long,
    ): UnpackedDatabase {
        val zip =
            when {
                passphrase.isNullOrEmpty() -> null
                size * MEMORY_COPIES > memory -> return UnpackedDatabase.Failed(BackupFileProblem.TOO_LARGE)
                else -> BudgetBackupFile.unseal(SystemFileSystem.source(file).buffered().use { it.readByteArray() }, passphrase)
            } ?: return UnpackedDatabase.Failed(BackupFileProblem.DAMAGED)
        return withScratchFile(zip, scratchDirectory, "unsealed", UnpackedDatabase::Failed, free) { BackupZip.unpack(it, scratchDirectory) }
    }

    private fun startsWith(
        bytes: ByteArray,
        prefix: ByteArray,
    ): Boolean = bytes.size >= prefix.size && bytes.copyOfRange(0, prefix.size).contentEquals(prefix)
}
