package app.tandemforactual.api.client

import app.tandemforactual.data.planning.BackupCheck
import app.tandemforactual.data.planning.BackupFileProblem
import app.tandemforactual.data.planning.BackupPhoto
import app.tandemforactual.data.planning.BudgetBackupFile
import app.tandemforactual.data.planning.BuiltBackup
import app.tandemforactual.data.planning.OpenedBackup
import kotlin.time.Clock
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * A whole-budget backup of the device's copy: Actual's database and metadata, which Actual can import, plus
 * [planningJson] when given, sealed with [passphrase] when one is set. With [download] false it never reaches Actual
 * and fails with `no_device_copy` when the device has no copy yet. [photos] go in as far as memory allows. The file is
 * read back before it is returned; it fails with [BACKUP_TOO_LARGE_ERROR], [BACKUP_NO_STORAGE_ERROR] or [BACKUP_UNREADABLE_ERROR] otherwise.
 */
suspend fun TandemApiClient.budgetBackup(
    budgetId: String,
    encryptionPassword: String?,
    budgetName: String,
    planningJson: String?,
    passphrase: String?,
    download: Boolean = true,
    photos: List<BackupPhoto> = emptyList(),
): BuiltBackup {
    val files = budgetFiles ?: throw TandemApiException("not_supported")
    val (database, encrypted) =
        call {
            val budget = budget(budgetId, encryptionPassword, download)
            budget.locked {
                val encrypted = budget.isEncryptedCopy()
                budget.snapshot(files, budgetId) to encrypted
            }
        }
    val metadata =
        buildJsonObject {
            put("id", budgetId)
            put("budgetName", budgetName)
            put("exportedBy", "Tandem")
            put("exportedAt", Clock.System.now().toEpochMilliseconds())
            if (encrypted) put(OpenedBackup.ENCRYPTED_BUDGET, true)
        }
    val built = BudgetBackupFile.build(database, metadata.toString(), planningJson, passphrase, photos)
    val error =
        when (built) {
            null -> BACKUP_TOO_LARGE_ERROR
            else -> BackupCheck.problem(built, passphrase, files.scratchDirectory, budgetId, database.size)?.let(::checkError)
        }
    if (error != null) throw TandemApiException(error)
    return checkNotNull(built)
}

private fun checkError(problem: BackupFileProblem) =
    if (problem == BackupFileProblem.NOT_ENOUGH_STORAGE) BACKUP_NO_STORAGE_ERROR else BACKUP_UNREADABLE_ERROR

const val BACKUP_TOO_LARGE_ERROR = "backup_too_large_to_make"
const val BACKUP_UNREADABLE_ERROR = "backup_unreadable_when_made"
const val BACKUP_NO_STORAGE_ERROR = "backup_check_without_storage"

/** Whether Actual encrypted this budget; a read that fails throws rather than calling it plain. */
private fun ActualDirectBudget.isEncryptedCopy() = db.first("SELECT 1 FROM tandem_prefs WHERE id = 'keyId' AND value IS NOT NULL") != null
