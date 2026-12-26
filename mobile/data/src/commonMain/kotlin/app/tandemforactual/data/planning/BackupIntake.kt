package app.tandemforactual.data.planning

import app.tandemforactual.data.actual.ZipArchive
import app.tandemforactual.data.actual.freeStorageBytes
import kotlinx.io.Buffer
import kotlinx.io.IOException
import kotlinx.io.RawSource
import kotlinx.io.Sink
import kotlinx.io.buffered
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem
import kotlinx.io.files.SystemTemporaryDirectory

/** What became of a file picked for restoring. */
sealed interface PickedBackup {
    /** The file is now at [path] in the scratch folder, for whoever holds it to delete with [BackupArchive.discard]. */
    data class Copied(
        val path: String,
        val displayName: String? = null,
    ) : PickedBackup

    data object TooLarge : PickedBackup

    data object NotEnoughStorage : PickedBackup

    data object Unreadable : PickedBackup

    /** The user left or cancelled while it was copied; nothing is left of it. */
    data object Cancelled : PickedBackup
}

/** Brings a picked backup into the scratch folder without ever holding it in memory, within the limit a download has. */
object BackupIntake {
    private const val CHUNK_BYTES = 64L * 1024
    private const val PROGRESS_SHIFT = 20

    val temporaryDirectory: String get() = SystemTemporaryDirectory.toString()

    /**
     * Copies [source] into a new file in [scratchDirectory], telling [progress] the bytes copied about every megabyte.
     * [declaredSize], when the provider states one, only serves the storage check; "too large" is decided by what is
     * really read. A [cancelled] copy stops and leaves no file.
     */
    fun copy(
        source: RawSource,
        declaredSize: Long?,
        scratchDirectory: String,
        free: Long = freeStorageBytes(scratchDirectory),
        limit: Long = ZipArchive.MAX_FILE_UNPACKED_BYTES,
        progress: (Long) -> Unit = {},
        cancelled: () -> Boolean = { false },
    ): PickedBackup {
        if (declaredSize != null && declaredSize > free) return PickedBackup.NotEnoughStorage
        val file = BackupZip.scratchFile(scratchDirectory, "picked")
        var result: PickedBackup = PickedBackup.Unreadable
        try {
            SystemFileSystem.createDirectories(Path(scratchDirectory))
            result = writeLimited(source, file, limit, progress, cancelled)
        } catch (_: UnreadableSource) {
            result = PickedBackup.Unreadable
        } catch (_: IOException) {
            result =
                if (ioProblem(scratchDirectory, free) == BackupFileProblem.NOT_ENOUGH_STORAGE) {
                    PickedBackup.NotEnoughStorage
                } else {
                    PickedBackup.Unreadable
                }
        } finally {
            if (result !is PickedBackup.Copied) deleteQuietly(file.toString())
        }
        return result
    }

    /** Takes the file at [path], which the app already copied, into [scratchDirectory] by moving it; a refused file is deleted. */
    fun take(
        path: String,
        scratchDirectory: String,
        limit: Long = ZipArchive.MAX_FILE_UNPACKED_BYTES,
    ): PickedBackup {
        val size = SystemFileSystem.metadataOrNull(Path(path))?.size ?: return PickedBackup.Unreadable
        val target = BackupZip.scratchFile(scratchDirectory, "picked")
        val taken =
            when {
                size > limit -> PickedBackup.TooLarge
                else -> move(path, scratchDirectory, target)
            }
        if (taken !is PickedBackup.Copied) deleteQuietly(path)
        return taken
    }

    private fun move(
        path: String,
        scratchDirectory: String,
        target: Path,
    ): PickedBackup =
        try {
            SystemFileSystem.createDirectories(Path(scratchDirectory))
            SystemFileSystem.atomicMove(Path(path), target)
            PickedBackup.Copied(target.toString())
        } catch (_: IOException) {
            PickedBackup.Unreadable
        }

    private fun writeLimited(
        source: RawSource,
        file: Path,
        limit: Long,
        progress: (Long) -> Unit,
        cancelled: () -> Boolean,
    ): PickedBackup {
        progress(0L)
        return source.use { input ->
            SystemFileSystem.sink(file).buffered().use { output -> pump(input, output, file, limit, progress, cancelled) }
        }
    }

    private fun pump(
        input: RawSource,
        output: Sink,
        file: Path,
        limit: Long,
        progress: (Long) -> Unit,
        cancelled: () -> Boolean,
    ): PickedBackup {
        val chunk = Buffer()
        var total = 0L
        var result: PickedBackup? = null
        while (result == null) {
            val read = readChunk(input, chunk)
            val before = total
            total += maxOf(read, 0L)
            result =
                when {
                    cancelled() -> PickedBackup.Cancelled
                    read < 0 -> PickedBackup.Copied(file.toString())
                    total > limit -> PickedBackup.TooLarge
                    else -> null
                }
            if (result == null) {
                output.write(chunk, read)
                if (total shr PROGRESS_SHIFT != before shr PROGRESS_SHIFT) progress(total)
            }
        }
        return result
    }

    private fun readChunk(
        input: RawSource,
        chunk: Buffer,
    ): Long =
        try {
            input.readAtMostTo(chunk, CHUNK_BYTES)
        } catch (error: IOException) {
            throw UnreadableSource(error)
        }

    private class UnreadableSource(
        cause: IOException,
    ) : Exception(cause)
}
