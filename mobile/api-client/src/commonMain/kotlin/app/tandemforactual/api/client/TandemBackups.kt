package app.tandemforactual.api.client

import app.tandemforactual.data.planning.BudgetBackupFile
import app.tandemforactual.data.planning.OpenedBackup
import kotlin.time.Clock
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * A whole-budget backup of the device's copy: Actual's database and metadata, which Actual can import, plus
 * [planningJson] when given, sealed with [passphrase] when one is set. With [download] false it never reaches Actual
 * and fails with `no_device_copy` when the device has no copy yet.
 */
suspend fun TandemApiClient.budgetBackup(
    budgetId: String,
    encryptionPassword: String?,
    budgetName: String,
    planningJson: String?,
    passphrase: String?,
    download: Boolean = true,
): ByteArray {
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
    return BudgetBackupFile.build(database, metadata.toString(), planningJson, passphrase)
}

/** Whether Actual encrypted this budget; a read that fails throws rather than calling it plain. */
private fun ActualDirectBudget.isEncryptedCopy() = db.first("SELECT 1 FROM tandem_prefs WHERE id = 'keyId' AND value IS NOT NULL") != null
