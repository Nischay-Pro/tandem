package app.tandemforactual.data.planning

import app.tandemforactual.data.actual.ZipArchive
import app.tandemforactual.data.actual.ZipFormatException
import app.tandemforactual.data.actual.ZipTooLargeException
import app.tandemforactual.data.actual.freeStorageBytes
import app.tandemforactual.data.json.longOrNull
import kotlin.uuid.Uuid
import kotlinx.io.Buffer
import kotlinx.io.IOException
import kotlinx.io.RawSink
import kotlinx.io.buffered
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem
import kotlinx.io.readByteArray
import kotlinx.serialization.json.JsonPrimitive

private const val MAX_TEXT_ENTRY_BYTES = 32L shl 20
private val SQLITE_HEADER = "SQLite format 3\u0000".encodeToByteArray()

internal fun rejected(problem: BackupFileProblem) = OpenedBackup.Rejected(problem)

internal fun deleteQuietly(path: String?) {
    if (path == null) return
    try {
        SystemFileSystem.delete(Path(path), mustExist = false)
    } catch (_: IOException) {
        return
    }
}

/** Writes [bytes] to a new file in [directory], runs [then] with it and deletes it, whatever happens. */
internal fun withScratchFile(
    bytes: ByteArray,
    directory: String,
    purpose: String,
    free: Long = freeStorageBytes(directory),
    then: (Path) -> OpenedBackup,
): OpenedBackup {
    if (free < bytes.size) return rejected(BackupFileProblem.NOT_ENOUGH_STORAGE)
    val file = BackupZip.scratchFile(directory, purpose)
    try {
        SystemFileSystem.createDirectories(Path(directory))
        SystemFileSystem.sink(file).buffered().use { it.write(bytes) }
        return then(file)
    } catch (_: IOException) {
        return rejected(BackupFileProblem.NOT_ENOUGH_STORAGE)
    } finally {
        deleteQuietly(file.toString())
    }
}

/** A whole-budget backup zip, unpacked with its database going straight to a file. */
internal object BackupZip {
    fun scratchFile(
        directory: String,
        purpose: String,
    ): Path = Path(directory, "backup-$purpose-${Uuid.random()}")

    fun open(
        zip: Path,
        scratchDirectory: String,
    ): OpenedBackup {
        val database = scratchFile(scratchDirectory, "database")
        val entries = Entries()
        val opened =
            try {
                SystemFileSystem.createDirectories(Path(scratchDirectory))
                ZipArchive.extract(zip.toString()) { entries.sinkFor(it, database) }
                contentsOf(database, entries)
            } catch (_: ZipTooLargeException) {
                rejected(BackupFileProblem.TOO_LARGE)
            } catch (_: ZipFormatException) {
                rejected(BackupFileProblem.DAMAGED)
            } catch (_: IOException) {
                rejected(BackupFileProblem.NOT_ENOUGH_STORAGE)
            }
        if (opened !is OpenedBackup.Contents) deleteQuietly(database.toString())
        return opened
    }

    private fun contentsOf(
        database: Path,
        entries: Entries,
    ): OpenedBackup {
        val size = SystemFileSystem.metadataOrNull(database)?.size
        val problem =
            when {
                size == null -> BackupFileProblem.NOT_A_BACKUP
                !startsWith(database, size) -> BackupFileProblem.NOT_A_BUDGET_DATABASE
                else -> null
            }
        if (problem != null) return rejected(problem)
        val metadataJson = entries.metadata.text()
        val metadata = metadataJson?.let { BackupPlanningFile.jsonObject(it) }
        val planning = entries.planning.text()?.let(BackupPlanningFile::read)
        val metadataBroken = metadataJson != null && metadata == null
        val planningBroken = entries.planning.present && planning == null
        if (metadataBroken || planningBroken) return rejected(BackupFileProblem.DAMAGED)
        return OpenedBackup.Contents(
            databasePath = database.toString(),
            metadataJson = metadataJson,
            planningRecords = planning?.records,
            budgetId = planning?.budgetId ?: metadata?.quotedText("id"),
            budgetName = planning?.budgetName ?: metadata?.quotedText("budgetName"),
            createdOn = planning?.createdOn,
            exportedAt = (metadata?.get("exportedAt") as? JsonPrimitive)?.longOrNull,
            planningInputs = planning?.inputs,
            databaseSize = size ?: 0L,
        )
    }

    private fun startsWith(
        database: Path,
        size: Long,
    ): Boolean {
        val header = SystemFileSystem.source(database).buffered().use { it.readByteArray(minOf(size, SQLITE_HEADER.size.toLong()).toInt()) }
        return header.contentEquals(SQLITE_HEADER)
    }

    private class Entries {
        val metadata = CappedText()
        val planning = CappedText()

        fun sinkFor(
            name: String,
            database: Path,
        ) = when (name) {
            BudgetBackupFile.DATABASE -> SystemFileSystem.sink(database).buffered()
            BudgetBackupFile.METADATA -> metadata.entry()
            BudgetBackupFile.PLANNING -> planning.entry()
            else -> null
        }
    }

    /** A zip entry's text, which stops the unpacking if it grows past what a backup's metadata could be. */
    private class CappedText : RawSink {
        private val buffer = Buffer()
        var present = false
            private set

        fun entry() = also { present = true }.buffered()

        override fun write(
            source: Buffer,
            byteCount: Long,
        ) {
            if (buffer.size + byteCount > MAX_TEXT_ENTRY_BYTES) throw ZipTooLargeException("entry too large")
            buffer.write(source, byteCount)
        }

        override fun flush() = Unit

        override fun close() = Unit

        fun text(): String? = if (present) buffer.readByteArray().decodeToString() else null
    }
}
