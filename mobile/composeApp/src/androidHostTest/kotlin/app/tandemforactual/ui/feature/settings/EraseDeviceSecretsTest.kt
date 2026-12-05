package app.tandemforactual.ui.feature.settings

import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.ui.core.security.DeviceAuthResult
import app.tandemforactual.ui.core.security.DeviceAuthenticator
import app.tandemforactual.ui.core.session.BackupSecrets
import app.tandemforactual.ui.core.session.DeviceCredentialStore
import app.tandemforactual.ui.core.session.EncryptedBudgetVault
import app.tandemforactual.ui.core.session.PendingEncryptedBudget
import kotlin.test.Test
import kotlin.test.assertEquals

class EraseDeviceSecretsTest {
    @Test
    fun erasingDeletesVaultsSavedPasswordsTheirChecksTheBackgroundKeyAndBackupSecrets() {
        val calls = mutableListOf<String>()
        val vault =
            object : EncryptedBudgetVault {
                override fun hasStore(budgetId: String) = false

                override suspend fun open(
                    budgetId: String,
                    password: String,
                ): TandemDatabase? = null

                override suspend fun create(
                    budgetId: String,
                    password: String,
                ): PendingEncryptedBudget = error("not used")

                override fun delete(budgetId: String) = Unit

                override fun deleteAll() {
                    calls += "vaults"
                }
            }
        val authenticator =
            object : DeviceAuthenticator {
                override fun isAvailable() = true

                override fun authenticate(
                    title: String,
                    onResult: (DeviceAuthResult) -> Unit,
                ) = onResult(DeviceAuthResult.SUCCESS)

                override fun deleteAllSecrets() {
                    calls += "secrets and checks"
                }
            }
        val keyStore =
            object : DeviceCredentialStore {
                override fun read(): String? = null

                override fun write(value: String) = Unit

                override fun clear() {
                    calls += "background key"
                    error("keystore unavailable")
                }
            }

        val backupSecrets = BackupSecrets(recordingStore(calls, "backup passphrase"), recordingStore(calls, "WebDAV password"))

        eraseDeviceSecrets(vault, authenticator, keyStore, backupSecrets)
        eraseDeviceSecrets(null, null, null, null)

        assertEquals(
            listOf("vaults", "secrets and checks", "background key", "backup passphrase", "WebDAV password"),
            calls,
        )
    }

    private fun recordingStore(
        calls: MutableList<String>,
        name: String,
    ) = object : DeviceCredentialStore {
        override fun read(): String? = "saved"

        override fun write(value: String) = Unit

        override fun clear() {
            calls += name
        }
    }
}
