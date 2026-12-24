package app.tandemforactual.api.client

import app.tandemforactual.data.planning.BackupArchive
import app.tandemforactual.data.planning.OpenedBackup
import app.tandemforactual.data.planning.UnpackedDatabase
import java.io.File
import kotlin.io.path.createTempDirectory
import kotlin.io.path.createTempFile

private val backupScratch = createTempDirectory("backup-scratch").toFile()

/** [BackupArchive.openFile] for a backup in memory, which is written to a file first. */
internal fun openBackupBytes(
    bytes: ByteArray,
    passphrase: String?,
): OpenedBackup {
    val file = createTempFile(backupScratch.toPath(), "picked", ".backup").toFile().apply { writeBytes(bytes) }
    return BackupArchive.openFile(file.path, passphrase, backupScratch.path)
}

/** The backup's database as bytes, unpacked from its plain backup file. */
internal val OpenedBackup.Contents.database: ByteArray?
    get() =
        backupPath?.let { path ->
            val ready = BackupArchive.unpackDatabase(path, null, backupScratch.path, databaseSize) as UnpackedDatabase.Ready
            File(ready.path).readBytes().also { File(ready.path).delete() }
        }
