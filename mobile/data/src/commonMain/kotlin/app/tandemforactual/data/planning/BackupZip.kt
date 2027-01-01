package app.tandemforactual.data.planning

import app.tandemforactual.data.actual.ZipArchive
import app.tandemforactual.data.actual.ZipFormatException
import app.tandemforactual.data.actual.ZipTooLargeException
import app.tandemforactual.data.actual.freeStorageBytes
import app.tandemforactual.data.actual.memoryForBudgetFiles
import app.tandemforactual.data.json.longOrNull
import kotlin.uuid.Uuid
import kotlinx.io.Buffer
import kotlinx.io.IOException
import kotlinx.io.RawSink
import kotlinx.io.Sink
import kotlinx.io.buffered
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem
import kotlinx.io.readByteArray
import kotlinx.serialization.json.JsonPrimitive

/** What a backup's metadata, planning text or JSON file may always hold, far above what ten years of planning writes. */
internal const val MAX_TEXT_BACKUP_BYTES = 8L shl 20

/** Reading text takes several times its size, so beyond the usual limit it may only use this share of the memory. */
private const val TEXT_MEMORY_SHARE = 8

/** Room for the list of a zip's entries, one for each photo. */
private const val BACKUP_TAIL_BYTES = 4L shl 20

/** The largest planning text, which versions that kept photos in it wrote large, that [memory] can read. */
internal fun textLimit(memory: Long): Long = maxOf(MAX_TEXT_BACKUP_BYTES, memory / TEXT_MEMORY_SHARE)

private const val LOW_STORAGE_BYTES = 16L shl 20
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

/** Why a file operation in [directory] failed: the storage is full, or what was read isn't a whole backup. */
internal fun ioProblem(
    directory: String,
    free: Long = freeStorageBytes(directory),
): BackupFileProblem = if (free < LOW_STORAGE_BYTES) BackupFileProblem.NOT_ENOUGH_STORAGE else BackupFileProblem.DAMAGED

/** Writes [bytes] to a new file in [directory], runs [then] with it and deletes it, whatever happens. */
internal fun <T> withScratchFile(
    bytes: ByteArray,
    directory: String,
    purpose: String,
    failed: (BackupFileProblem) -> T,
    free: Long,
    then: (Path) -> T,
): T {
    if (free < bytes.size) return failed(BackupFileProblem.NOT_ENOUGH_STORAGE)
    val file = BackupZip.scratchFile(directory, purpose)
    try {
        SystemFileSystem.createDirectories(Path(directory))
        SystemFileSystem.sink(file).buffered().use { it.write(bytes) }
        return then(file)
    } catch (_: IOException) {
        return failed(ioProblem(directory))
    } finally {
        deleteQuietly(file.toString())
    }
}

/** A whole-budget backup zip, read for its metadata and planning, or unpacked for its database. */
internal object BackupZip {
    fun scratchFile(
        directory: String,
        purpose: String,
    ): Path = Path(directory, "backup-$purpose-${Uuid.random()}")

    /** What the zip at [zip] holds besides its database, which is only checked; [origin] is the file the backup came from. */
    fun open(
        zip: Path,
        origin: String,
        scratchDirectory: String,
        memory: Long = memoryForBudgetFiles(),
    ): OpenedBackup {
        val entries = Entries(textLimit(memory))
        return try {
            ZipArchive.extract(zip.toString(), tailBytes = BACKUP_TAIL_BYTES, damaged = entries::skipDamaged) {
                entries.sinkFor(it)
            }
            contentsOf(origin, entries)
        } catch (_: ZipTooLargeException) {
            rejected(BackupFileProblem.TOO_LARGE)
        } catch (_: ZipFormatException) {
            rejected(BackupFileProblem.DAMAGED)
        } catch (_: IOException) {
            rejected(ioProblem(scratchDirectory))
        }
    }

    /** The zip's database in a new file in [scratchDirectory], which is gone again if it couldn't be unpacked whole. */
    fun unpack(
        zip: Path,
        scratchDirectory: String,
    ): UnpackedDatabase {
        val database = scratchFile(scratchDirectory, "database")
        var unpacked: UnpackedDatabase? = null
        try {
            SystemFileSystem.createDirectories(Path(scratchDirectory))
            ZipArchive.extract(zip.toString(), tailBytes = BACKUP_TAIL_BYTES) { name ->
                if (name == BudgetBackupFile.DATABASE) SystemFileSystem.sink(database).buffered() else null
            }
            unpacked =
                if (SystemFileSystem.exists(database)) {
                    UnpackedDatabase.Ready(database.toString())
                } else {
                    UnpackedDatabase.Failed(BackupFileProblem.NOT_A_BACKUP)
                }
        } catch (_: ZipTooLargeException) {
            unpacked = UnpackedDatabase.Failed(BackupFileProblem.TOO_LARGE)
        } catch (_: ZipFormatException) {
            unpacked = UnpackedDatabase.Failed(BackupFileProblem.DAMAGED)
        } catch (_: IOException) {
            unpacked = UnpackedDatabase.Failed(ioProblem(scratchDirectory))
        } finally {
            if (unpacked !is UnpackedDatabase.Ready) deleteQuietly(database.toString())
        }
        return unpacked
    }

    /** The photos [ids] of the zip as files in [scratchDirectory], by id; null, after [failed] heard why, when it can't. */
    fun unpackPhotos(
        zip: Path,
        scratchDirectory: String,
        ids: Set<String>,
        failed: (BackupFileProblem) -> Unit,
    ): Map<String, String>? {
        val files = mutableMapOf<String, String>()
        var whole = false
        return try {
            SystemFileSystem.createDirectories(Path(scratchDirectory))
            ZipArchive.extract(zip.toString(), tailBytes = BACKUP_TAIL_BYTES) { name ->
                val id = name.removePrefix(BudgetBackupFile.PHOTO_FOLDER)
                if (id == name || id !in ids) {
                    null
                } else {
                    // The file is named here, never from the zip, so no entry can choose where it lands.
                    val file = scratchFile(scratchDirectory, "photo")
                    files[id] = file.toString()
                    SystemFileSystem.sink(file).buffered()
                }
            }
            whole = true
            files
        } catch (_: ZipFormatException) {
            failed(BackupFileProblem.DAMAGED)
            null
        } catch (_: IOException) {
            // Asked before the files are deleted, which frees what was missing.
            failed(ioProblem(scratchDirectory))
            null
        } finally {
            if (!whole) files.values.forEach(::deleteQuietly)
        }
    }

    private fun contentsOf(
        origin: String,
        entries: Entries,
    ): OpenedBackup {
        val problem =
            when {
                !entries.database.present -> BackupFileProblem.NOT_A_BACKUP
                !entries.database.startsLikeSqlite() -> BackupFileProblem.NOT_A_BUDGET_DATABASE
                else -> null
            }
        if (problem != null) return rejected(problem)
        // Reading an entry's text empties it.
        val planningText = entries.planning.text()
        if (planningText?.let(BackupPlanningFile::isNewer) == true) return rejected(BackupFileProblem.NEWER_VERSION)
        val metadataJson = entries.metadata.text()
        val metadata = metadataJson?.let { BackupPlanningFile.jsonObject(it) }
        val planning = planningText?.let(BackupPlanningFile::read)
        val metadataBroken = metadataJson != null && metadata == null
        val planningBroken = entries.planning.present && planning == null
        if (metadataBroken || planningBroken) return rejected(BackupFileProblem.DAMAGED)
        return OpenedBackup.Contents(
            backupPath = origin,
            metadataJson = metadataJson,
            planningRecords = planning?.records,
            budgetId = planning?.budgetId ?: metadata?.quotedText("id"),
            budgetName = planning?.budgetName ?: metadata?.quotedText("budgetName"),
            createdOn = planning?.createdOn,
            exportedAt = (metadata?.get("exportedAt") as? JsonPrimitive)?.longOrNull,
            planningInputs = planning?.inputs,
            databaseSize = entries.database.size,
            photoIds = entries.photos,
        )
    }

    private class Entries(
        planningLimit: Long,
    ) {
        val database = DatabaseHeader()
        val metadata = CappedText(MAX_TEXT_BACKUP_BYTES)
        val planning = CappedText(planningLimit)
        val photos = mutableSetOf<String>()

        /** Entries this version doesn't know are passed over, so a later one can add some. */
        fun sinkFor(name: String) =
            when {
                name == BudgetBackupFile.DATABASE -> database.entry()
                name == BudgetBackupFile.METADATA -> metadata.entry()
                name == BudgetBackupFile.PLANNING -> planning.entry()
                name.startsWith(BudgetBackupFile.PHOTO_FOLDER) -> photo(name.removePrefix(BudgetBackupFile.PHOTO_FOLDER))
                else -> null
            }

        /** A photo is read through for its checksum and size and not kept; one larger than any kept is passed over. */
        private fun photo(id: String): Sink {
            photos += id
            var size = 0L
            return object : RawSink {
                override fun write(
                    source: Buffer,
                    byteCount: Long,
                ) {
                    source.skip(byteCount)
                    size += byteCount
                    if (size > ReceiptPhotos.MAX_PHOTO_BYTES) photos -= id
                }

                override fun flush() = Unit

                override fun close() = Unit
            }.buffered()
        }

        fun skipDamaged(name: String): Boolean =
            name.startsWith(BudgetBackupFile.PHOTO_FOLDER).also { if (it) photos -= name.removePrefix(BudgetBackupFile.PHOTO_FOLDER) }
    }

    /** The first bytes and the size of the database entry, which is checked as it streams past and never stored. */
    private class DatabaseHeader : RawSink {
        private val header = Buffer()
        var size = 0L
            private set
        var present = false
            private set

        fun entry() = also { present = true }.buffered()

        fun startsLikeSqlite() = header.copy().readByteArray().contentEquals(SQLITE_HEADER)

        override fun write(
            source: Buffer,
            byteCount: Long,
        ) {
            val keep = minOf(byteCount, SQLITE_HEADER.size - header.size)
            if (keep > 0) source.copyTo(header, 0, keep)
            source.skip(byteCount)
            size += byteCount
        }

        override fun flush() = Unit

        override fun close() = Unit
    }

    /** A zip entry's text, which stops the unpacking if it grows past what a backup's metadata could be. */
    private class CappedText(
        private val limit: Long,
    ) : RawSink {
        private val buffer = Buffer()
        var present = false
            private set

        fun entry() = also { present = true }.buffered()

        override fun write(
            source: Buffer,
            byteCount: Long,
        ) {
            if (buffer.size + byteCount > limit) throw ZipTooLargeException("entry too large")
            buffer.write(source, byteCount)
        }

        override fun flush() = Unit

        override fun close() = Unit

        fun text(): String? = if (present) buffer.readByteArray().decodeToString() else null
    }
}
