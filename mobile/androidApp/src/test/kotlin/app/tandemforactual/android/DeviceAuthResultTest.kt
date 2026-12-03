package app.tandemforactual.android

import androidx.biometric.BiometricPrompt
import app.tandemforactual.ui.core.security.BiometricKind
import app.tandemforactual.ui.core.security.DeviceAuthResult
import org.junit.Assert.assertEquals
import org.junit.Test

class DeviceAuthResultTest {
    @Test
    fun dismissingThePromptIsQuietButALockoutOrMissingSensorIsExplained() {
        listOf(
            BiometricPrompt.ERROR_CANCELED,
            BiometricPrompt.ERROR_USER_CANCELED,
            BiometricPrompt.ERROR_NEGATIVE_BUTTON,
            BiometricPrompt.ERROR_TIMEOUT,
        ).forEach { assertEquals(DeviceAuthResult.CANCELLED, biometricPromptFailure(it)) }
        assertEquals(DeviceAuthResult.LOCKED_OUT, biometricPromptFailure(BiometricPrompt.ERROR_LOCKOUT))
        assertEquals(DeviceAuthResult.LOCKED_OUT, biometricPromptFailure(BiometricPrompt.ERROR_LOCKOUT_PERMANENT))
        assertEquals(DeviceAuthResult.UNAVAILABLE, biometricPromptFailure(BiometricPrompt.ERROR_HW_UNAVAILABLE))
    }

    @Test
    fun onlyASingleSensorIsNamed() {
        assertEquals(BiometricKind.FINGERPRINT, biometricKindFor(fingerprint = true, face = false))
        assertEquals(BiometricKind.FACE, biometricKindFor(fingerprint = false, face = true))
        assertEquals(BiometricKind.ANY, biometricKindFor(fingerprint = true, face = true))
        assertEquals(BiometricKind.ANY, biometricKindFor(fingerprint = false, face = false))
    }
}
