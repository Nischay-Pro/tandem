package app.tandemforactual.ui

import app.tandemforactual.data.planning.BudgetBackupFile
import kotlinx.coroutines.runBlocking

/** The bytes of a backup without receipt photos. */
internal fun backupBytes(
    database: ByteArray,
    metadataJson: String,
    planningJson: String?,
    passphrase: String?,
): ByteArray = runBlocking { BudgetBackupFile.build(database, metadataJson, planningJson, passphrase)!!.bytes }
