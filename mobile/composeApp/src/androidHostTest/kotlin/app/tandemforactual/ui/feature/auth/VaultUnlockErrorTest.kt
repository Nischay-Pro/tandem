package app.tandemforactual.ui.feature.auth

import app.tandemforactual.ui.core.session.EncryptedBudgetUnlockResult
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class VaultUnlockErrorTest {
    @Test
    fun onlyAPasswordThatDoesntOpenTheBudgetCountsAsWrong() {
        assertEquals(
            setOf(EncryptedBudgetUnlockResult.WRONG_PASSWORD, EncryptedBudgetUnlockResult.VAULT_KEPT_FOR_UNSENT_EDITS),
            EncryptedBudgetUnlockResult.entries.filter { it.rejectsPassword() }.toSet(),
        )
        assertFalse(EncryptedBudgetUnlockResult.FAILED.rejectsPassword())
    }

    @Test
    fun eachResultExplainsWhatToDoNext() {
        assertNull(vaultUnlockError(EncryptedBudgetUnlockResult.UNLOCKED, fromBiometrics = false))
        val wrong = EncryptedBudgetUnlockResult.WRONG_PASSWORD
        assertTrue(vaultUnlockError(wrong, fromBiometrics = true).orEmpty().startsWith("Your saved password"))
        assertTrue(vaultUnlockError(wrong, fromBiometrics = false).orEmpty().startsWith("That password didn’t"))
        assertTrue(
            vaultUnlockError(EncryptedBudgetUnlockResult.VAULT_KEPT_FOR_UNSENT_EDITS, fromBiometrics = false)
                .orEmpty()
                .contains("changes Actual doesn’t have yet"),
        )
        assertTrue(vaultUnlockError(EncryptedBudgetUnlockResult.TOO_MANY_ATTEMPTS, fromBiometrics = false).orEmpty().startsWith("Too many"))
        assertTrue(vaultUnlockError(EncryptedBudgetUnlockResult.NEEDS_CONNECTION, fromBiometrics = false).orEmpty().startsWith("Connect"))
        assertEquals(
            "Tandem couldn’t check that password with Actual. Try again.",
            vaultUnlockError(EncryptedBudgetUnlockResult.FAILED, fromBiometrics = true),
        )
    }
}
