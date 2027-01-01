package app.tandemforactual.data.planning

import app.tandemforactual.data.actual.freeStorageBytes
import app.tandemforactual.data.actual.memoryForBudgetFiles
import kotlinx.io.IOException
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
    NEWER_VERSION,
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
        val photoIds: Set<String> = emptySet(),
        /** Photos unpacked for a restore, by record id. Only this app names these files, never the backup. */
        val photoFiles: Map<String, String> = emptyMap(),
    ) : OpenedBackup {
        val hasDatabase: Boolean get() = backupPath != null

        /** How many photos the backup names but can't give back, left out or damaged. */
        val photosMissing: Int get() = missingPhotos(planningRecords.orEmpty(), photoIds).size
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
    const val PLANNING_VERSION = 1
    const val INPUTS_FIELD = "inputs"
    private const val HEADER_BYTES = 16L
    private const val MEMORY_COPIES = 4L
    private val ZIP_SIGNATURE = "PK".encodeToByteArray()

    /**
     * Opens the backup file at [path], reading only its metadata and planning text: a budget's database stays in the
     * file until [unpackDatabase] needs it. A sealed one is unsealed to a scratch file that is deleted once read.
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
            BudgetBackupFile.isSealed(header) -> openSealed(file, header, size, passphrase, scratchDirectory, memory)
            startsWith(header, ZIP_SIGNATURE) -> BackupZip.open(file, path, scratchDirectory, memory)
            size > textLimit(memory) -> rejected(BackupFileProblem.TOO_LARGE)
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
        if (free < databaseSize) return UnpackedDatabase.Failed(BackupFileProblem.NOT_ENOUGH_STORAGE)
        return withZip(path, passphrase, scratchDirectory, memory, free, UnpackedDatabase::Failed) {
            BackupZip.unpack(it, scratchDirectory)
        }
    }

    /**
     * [backup] with each photo unpacked to a file in [scratchDirectory], listed in its photo files until
     * [discardPhotos] deletes them. A photo that can't be given back loses its record. Rejected, saying why, when
     * the file can't be read again.
     */
    fun unpackPhotos(
        backup: OpenedBackup.Contents,
        passphrase: String?,
        scratchDirectory: String,
        memory: Long = memoryForBudgetFiles(),
        free: Long = freeStorageBytes(scratchDirectory),
    ): OpenedBackup {
        val path = backup.backupPath
        val records = backup.planningRecords
        val noPhotos = backup.photoIds.isEmpty() && backup.photosMissing == 0
        if (path == null || records == null || noPhotos) return backup
        val missing = missingPhotos(records, backup.photoIds).toSet()
        val named = records.filter { it.second == ReceiptPhotos.TYPE }.mapTo(HashSet()) { it.first }
        var problem = BackupFileProblem.DAMAGED
        val files =
            withZip<Map<String, String>?>(path, passphrase, scratchDirectory, memory, free, { null.also { _ -> problem = it } }) { zip ->
                BackupZip.unpackPhotos(zip, scratchDirectory, backup.photoIds.intersect(named)) { problem = it }
            } ?: return rejected(problem)
        val restorable = records.filterNot { (id, type, _) -> type == ReceiptPhotos.TYPE && id in missing }
        return backup.copy(planningRecords = restorable, photoFiles = files)
    }

    fun discardPhotos(backup: OpenedBackup.Contents) {
        backup.photoFiles.values.forEach(::deleteQuietly)
    }

    /** Deletes a backup file or database file this made, whenever it's done with. */
    fun discard(path: String?) = deleteQuietly(path)

    private fun openSealed(
        file: Path,
        header: ByteArray,
        size: Long,
        passphrase: String?,
        scratchDirectory: String,
        memory: Long,
    ): OpenedBackup {
        if (!BudgetBackupFile.isCurrentVersion(header) && !BudgetBackupFile.isFirstVersion(header)) {
            return rejected(BackupFileProblem.NEWER_VERSION)
        }
        if (passphrase.isNullOrEmpty()) return OpenedBackup.NeedsPassphrase
        val free = freeStorageBytes(scratchDirectory)
        return withUnsealed(file, header, size, passphrase, scratchDirectory, memory, free, { it }) {
            BackupZip.open(it, file.toString(), scratchDirectory, memory)
        }
    }

    /** Runs [then] with the backup's zip, which for a sealed file is unsealed to a scratch file first. */
    private fun <T> withZip(
        path: String,
        passphrase: String?,
        scratchDirectory: String,
        memory: Long,
        free: Long,
        failed: (BackupFileProblem) -> T,
        then: (Path) -> T,
    ): T {
        val file = Path(path)
        val size = SystemFileSystem.metadataOrNull(file)?.size ?: return failed(BackupFileProblem.NOT_A_BACKUP)
        val header = SystemFileSystem.source(file).buffered().use { it.readByteArray(minOf(size, HEADER_BYTES).toInt()) }
        return when {
            !BudgetBackupFile.isSealed(header) -> {
                then(file)
            }

            passphrase.isNullOrEmpty() -> {
                failed(BackupFileProblem.DAMAGED)
            }

            else -> {
                val wrong = { opened: OpenedBackup ->
                    failed((opened as? OpenedBackup.Rejected)?.problem ?: BackupFileProblem.DAMAGED)
                }
                withUnsealed(file, header, size, passphrase, scratchDirectory, memory, free, wrong, then)
            }
        }
    }

    private fun <T> withUnsealed(
        file: Path,
        header: ByteArray,
        size: Long,
        passphrase: String,
        scratchDirectory: String,
        memory: Long,
        free: Long,
        failed: (OpenedBackup) -> T,
        then: (Path) -> T,
    ): T {
        // The first version is a single block, so it is opened in memory.
        val first = BudgetBackupFile.isFirstVersion(header)
        if (first && size * MEMORY_COPIES > memory) return failed(rejected(BackupFileProblem.TOO_LARGE))
        if (free < size) return failed(rejected(BackupFileProblem.NOT_ENOUGH_STORAGE))
        val zip = BackupZip.scratchFile(scratchDirectory, "unsealed")
        return try {
            SystemFileSystem.createDirectories(Path(scratchDirectory))
            val unsealed = unseal(file, zip, first, passphrase)
            when (unsealed) {
                Unsealed.DONE -> then(zip)
                Unsealed.WRONG_PASSPHRASE -> failed(OpenedBackup.WrongPassphrase)
                Unsealed.DAMAGED -> failed(rejected(BackupFileProblem.DAMAGED))
            }
        } catch (_: IOException) {
            failed(rejected(ioProblem(scratchDirectory)))
        } finally {
            deleteQuietly(zip.toString())
        }
    }

    private fun unseal(
        file: Path,
        zip: Path,
        first: Boolean,
        passphrase: String,
    ): Unsealed =
        SystemFileSystem.source(file).buffered().use { source ->
            SystemFileSystem.sink(zip).buffered().use { sink ->
                if (first) {
                    val opened = BudgetBackupFile.unseal(source.readByteArray(), passphrase)
                    opened?.let(sink::write)
                    if (opened == null) Unsealed.WRONG_PASSPHRASE else Unsealed.DONE
                } else {
                    BackupSeal.open(source, passphrase, sink)
                }
            }
        }

    private fun startsWith(
        bytes: ByteArray,
        prefix: ByteArray,
    ): Boolean = bytes.size >= prefix.size && bytes.copyOfRange(0, prefix.size).contentEquals(prefix)
}
