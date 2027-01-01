package app.tandemforactual.data.planning

import app.tandemforactual.data.actual.freeStorageBytes

/** Reads back a backup just made, before anyone is told it is saved. */
object BackupCheck {
    /**
     * Why [built] doesn't open as a backup of [budgetId] with a database of [databaseSize] bytes and all its photos,
     * or null when it does. The check needs room in [scratchDirectory] for the file, twice when it is sealed.
     */
    fun problem(
        built: BuiltBackup,
        passphrase: String?,
        scratchDirectory: String,
        budgetId: String,
        databaseSize: Int,
        free: Long = freeStorageBytes(scratchDirectory),
    ): BackupFileProblem? =
        withScratchFile(built.bytes, scratchDirectory, "check", { it }, free) { file ->
            val opened = BackupArchive.openFile(file.toString(), passphrase, scratchDirectory)
            val whole =
                opened is OpenedBackup.Contents &&
                    opened.hasDatabase &&
                    opened.databaseSize == databaseSize.toLong() &&
                    opened.metadataJson?.let(BackupPlanningFile::jsonObject)?.quotedText("id") == budgetId &&
                    opened.photoIds.containsAll(built.photosIncluded)
            if (whole) null else (opened as? OpenedBackup.Rejected)?.problem ?: BackupFileProblem.DAMAGED
        }
}
