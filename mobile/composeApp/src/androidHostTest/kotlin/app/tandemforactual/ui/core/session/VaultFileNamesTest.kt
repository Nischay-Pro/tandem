package app.tandemforactual.ui.core.session

import kotlin.test.Test
import kotlin.test.assertEquals

private const val VAULT = "budget-1B4E28BA-2FA1-11D2-883F-0016D3CCA427.db"

class VaultFileNamesTest {
    @Test
    fun onlyAVaultAndTheFilesBesideItAreVaultFiles() {
        val names = listOf(VAULT, "$VAULT-wal", "$VAULT-shm", "$VAULT-journal", "tandem.db", "budget-notes.db", "$VAULT.bak")

        assertEquals(names.take(4), names.filter(::isVaultFile))
    }
}
