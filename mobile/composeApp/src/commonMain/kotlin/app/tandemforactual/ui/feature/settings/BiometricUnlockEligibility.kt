package app.tandemforactual.ui.feature.settings

internal fun canEnableBiometricUnlock(
    encryptedBudget: Boolean,
    hasEncryptionPassword: Boolean,
    canStoreSecrets: Boolean,
    deviceAuthenticationAvailable: Boolean,
): Boolean =
    if (encryptedBudget) {
        hasEncryptionPassword && canStoreSecrets
    } else {
        deviceAuthenticationAvailable
    }
