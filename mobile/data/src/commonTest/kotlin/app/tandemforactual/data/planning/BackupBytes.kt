package app.tandemforactual.data.planning

import kotlinx.coroutines.runBlocking

/** The bytes of a backup without receipt photos. */
fun backupBytes(
    database: ByteArray,
    metadataJson: String,
    planningJson: String?,
    passphrase: String?,
): ByteArray = runBlocking { BudgetBackupFile.build(database, metadataJson, planningJson, passphrase)!!.bytes }
