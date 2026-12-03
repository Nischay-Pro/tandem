package app.tandemforactual.ui.feature.settings

import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.ui.core.security.DeviceAuthResult
import app.tandemforactual.ui.core.security.DeviceAuthenticator
import app.tandemforactual.ui.core.session.DeviceCredentialStore
import app.tandemforactual.ui.core.session.EncryptedBudgetVault
import app.tandemforactual.ui.core.session.PendingEncryptedBudget
import kotlin.test.Test
import kotlin.test.assertEquals

class EraseDeviceSecretsTest {
    @Test
    fun erasingDeletesVaultsSavedPasswordsTheirChecksAndTheBackgroundKey() {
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

        eraseDeviceSecrets(vault, authenticator, keyStore)
        eraseDeviceSecrets(null, null, null)

        assertEquals(listOf("vaults", "secrets and checks", "background key"), calls)
    }
}
