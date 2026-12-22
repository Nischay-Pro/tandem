package app.tandemforactual.ui.feature.auth

import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.EncryptedBudgetUnlockResult
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.auth_other_password_wrong
import app.tandemforactual.ui.generated.resources.auth_password_check_failed
import app.tandemforactual.ui.generated.resources.auth_password_rejected_changes_kept
import app.tandemforactual.ui.generated.resources.auth_saved_password_stopped_working
import app.tandemforactual.ui.generated.resources.auth_too_many_attempts
import app.tandemforactual.ui.generated.resources.auth_unlock_needs_connection
import app.tandemforactual.ui.generated.resources.auth_unlock_needs_sign_in
import app.tandemforactual.ui.generated.resources.session_api_budget_key_unsupported
import app.tandemforactual.ui.generated.resources.unlock_budget_password_rejected
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull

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
        assertEquals(uiText(Res.string.auth_saved_password_stopped_working), vaultUnlockError(wrong, fromBiometrics = true))
        assertEquals(uiText(Res.string.unlock_budget_password_rejected), vaultUnlockError(wrong, fromBiometrics = false))
        assertEquals(
            uiText(Res.string.auth_password_rejected_changes_kept),
            vaultUnlockError(EncryptedBudgetUnlockResult.VAULT_KEPT_FOR_UNSENT_EDITS, fromBiometrics = false),
        )
        assertNull(vaultUnlockError(EncryptedBudgetUnlockResult.NEEDS_VAULT_PASSWORD, fromBiometrics = false))
        assertNull(vaultUnlockError(EncryptedBudgetUnlockResult.NEEDS_VAULT_PASSWORD_FOR_PLANS, fromBiometrics = false))
        assertEquals(
            uiText(Res.string.auth_unlock_needs_sign_in),
            vaultUnlockError(EncryptedBudgetUnlockResult.NEEDS_SIGN_IN, fromBiometrics = false),
        )
        assertEquals(
            uiText(Res.string.auth_other_password_wrong),
            vaultUnlockError(EncryptedBudgetUnlockResult.VAULT_PASSWORD_WRONG, fromBiometrics = false),
        )
        assertEquals(
            uiText(Res.string.auth_too_many_attempts),
            vaultUnlockError(EncryptedBudgetUnlockResult.TOO_MANY_ATTEMPTS, fromBiometrics = false),
        )
        assertEquals(
            uiText(Res.string.auth_unlock_needs_connection),
            vaultUnlockError(EncryptedBudgetUnlockResult.NEEDS_CONNECTION, fromBiometrics = false),
        )
        assertEquals(
            uiText(Res.string.session_api_budget_key_unsupported),
            vaultUnlockError(EncryptedBudgetUnlockResult.NEEDS_TANDEM_UPDATE, fromBiometrics = true),
        )
        assertEquals(
            uiText(Res.string.auth_password_check_failed),
            vaultUnlockError(EncryptedBudgetUnlockResult.FAILED, fromBiometrics = true),
        )
    }
}
