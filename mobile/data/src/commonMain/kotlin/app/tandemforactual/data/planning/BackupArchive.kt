package app.tandemforactual.data.planning

import app.tandemforactual.data.actual.memoryForBudgetFiles
import kotlinx.io.buffered
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem
import kotlinx.io.files.SystemTemporaryDirectory
import kotlinx.io.readByteArray
import kotlinx.serialization.json.JsonObject

/** Why a file couldn't be opened as a backup. */
enum class BackupFileProblem {
    NOT_A_BACKUP,
    DAMAGED,
    NOT_A_BUDGET_DATABASE,
    TOO_LARGE,
    NOT_ENOUGH_STORAGE,
}

sealed interface OpenedBackup {
    /**
     * A readable backup. The budget database is a file at [databasePath] of [databaseSize] bytes, null for a
     * planning-only backup, which whoever holds the backup deletes with [discard]; [planningRecords] is null when the
     * backup carries no planning records. [exportedAt] is the epoch millis written into a budget backup's metadata.
     */
    data class Contents(
        val databasePath: String?,
        val metadataJson: String?,
        val planningRecords: List<Triple<String, String, JsonObject>>?,
        val budgetId: String?,
        val budgetName: String?,
        val createdOn: String?,
        val exportedAt: Long?,
        val planningInputs: JsonObject? = null,
        val databaseSize: Long = 0L,
    ) : OpenedBackup {
        /** Deletes the database file, which is gone after the budget is restored, the restore is cancelled or it fails. */
        fun discard() = deleteQuietly(databasePath)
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

    /** [openFile] for a backup already in memory, which is written to [scratchDirectory] first. */
    fun open(
        bytes: ByteArray,
        passphrase: String?,
        scratchDirectory: String? = null,
    ): OpenedBackup {
        val directory = scratchDirectory ?: SystemTemporaryDirectory.toString()
        return withScratchFile(bytes, directory, "picked") { openFile(it.toString(), passphrase, directory) }
    }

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
            startsWith(header, ZIP_SIGNATURE) -> BackupZip.open(file, scratchDirectory)
            size * MEMORY_COPIES > memory -> rejected(BackupFileProblem.TOO_LARGE)
            else -> BackupPlanningFile.open(SystemFileSystem.source(file).buffered().use { it.readByteArray() }, passphrase)
        }
    }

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
        return withScratchFile(zip, scratchDirectory, "unsealed") { BackupZip.open(it, scratchDirectory) }
    }
}
