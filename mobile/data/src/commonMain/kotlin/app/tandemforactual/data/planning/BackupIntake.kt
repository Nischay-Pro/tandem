package app.tandemforactual.data.planning

import app.tandemforactual.data.actual.freeStorageBytes
import kotlinx.io.IOException
import kotlinx.io.buffered
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem
import kotlinx.io.files.SystemTemporaryDirectory

/** What became of a file picked for restoring. */
sealed interface PickedBackup {
    /** The file is now at [path] in the scratch folder, for whoever holds it to delete with [BackupArchive.discard]. */
    data class Copied(
        val path: String,
    ) : PickedBackup

    data object TooLarge : PickedBackup

    data object NotEnoughStorage : PickedBackup

    data object Unreadable : PickedBackup
}

/** Brings a picked backup into the scratch folder as a file. */
object BackupIntake {
    val temporaryDirectory: String get() = SystemTemporaryDirectory.toString()

    /** Writes [bytes] to a new file in [scratchDirectory]. */
    fun copy(
        bytes: ByteArray,
        scratchDirectory: String,
        free: Long = freeStorageBytes(scratchDirectory),
    ): PickedBackup {
        if (free < bytes.size) return PickedBackup.NotEnoughStorage
        val file = BackupZip.scratchFile(scratchDirectory, "picked")
        try {
            SystemFileSystem.createDirectories(Path(scratchDirectory))
            SystemFileSystem.sink(file).buffered().use { it.write(bytes) }
            return PickedBackup.Copied(file.toString())
        } catch (_: IOException) {
            deleteQuietly(file.toString())
            return if (ioProblem(scratchDirectory, free) == BackupFileProblem.NOT_ENOUGH_STORAGE) {
                PickedBackup.NotEnoughStorage
            } else {
                PickedBackup.Unreadable
            }
        }
    }
}
