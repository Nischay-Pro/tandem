package app.tandemforactual.api.client

import app.tandemforactual.data.planning.OpenedBackup
import java.io.File

/** The backup's database as bytes, read from the file it was unpacked to. */
internal val OpenedBackup.Contents.database: ByteArray?
    get() = databasePath?.let { File(it).readBytes() }
