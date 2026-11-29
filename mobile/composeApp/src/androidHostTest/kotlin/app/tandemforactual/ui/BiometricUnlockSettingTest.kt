package app.tandemforactual.ui

import app.tandemforactual.ui.feature.auth.biometricUnlockAfterPasswordChoice
import app.tandemforactual.ui.feature.auth.biometricUnlockAfterUnlock
import app.tandemforactual.ui.feature.settings.canEnableBiometricUnlock
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class BiometricUnlockSettingTest {
    @Test
    fun encryptedBudgetNeedsAStoredPasswordAndBiometricSecretStorage() {
        assertFalse(
            canEnableBiometricUnlock(
                encryptedBudget = true,
                hasEncryptionPassword = true,
                canStoreSecrets = false,
                deviceAuthenticationAvailable = true,
            ),
        )
        assertFalse(
            canEnableBiometricUnlock(
                encryptedBudget = true,
                hasEncryptionPassword = false,
                canStoreSecrets = true,
                deviceAuthenticationAvailable = true,
            ),
        )
        assertTrue(
            canEnableBiometricUnlock(
                encryptedBudget = true,
                hasEncryptionPassword = true,
                canStoreSecrets = true,
                deviceAuthenticationAvailable = true,
            ),
        )
    }

    @Test
    fun unencryptedBudgetUsesDeviceAuthenticationAvailability() {
        assertTrue(
            canEnableBiometricUnlock(
                encryptedBudget = false,
                hasEncryptionPassword = false,
                canStoreSecrets = false,
                deviceAuthenticationAvailable = true,
            ),
        )
        assertFalse(
            canEnableBiometricUnlock(
                encryptedBudget = false,
                hasEncryptionPassword = false,
                canStoreSecrets = true,
                deviceAuthenticationAvailable = false,
            ),
        )
    }

    @Test
    fun followsHowTheEncryptedBudgetWasUnlocked() {
        assertTrue(biometricUnlockAfterUnlock(current = false, fromBiometrics = true, kept = null))
        assertTrue(biometricUnlockAfterUnlock(current = false, fromBiometrics = false, kept = true))
        assertFalse(biometricUnlockAfterUnlock(current = true, fromBiometrics = false, kept = false))
        assertTrue(biometricUnlockAfterUnlock(current = true, fromBiometrics = false, kept = null))
        assertFalse(biometricUnlockAfterUnlock(current = false, fromBiometrics = false, kept = null))
    }

    @Test
    fun unavailableBudgetPasswordStorageDoesNotDisableTheAppLock() {
        assertTrue(
            biometricUnlockAfterPasswordChoice(
                current = true,
                canStorePassword = false,
                rememberPassword = true,
            ),
        )
        assertFalse(
            biometricUnlockAfterPasswordChoice(
                current = true,
                canStorePassword = true,
                rememberPassword = false,
            ),
        )
    }
}
