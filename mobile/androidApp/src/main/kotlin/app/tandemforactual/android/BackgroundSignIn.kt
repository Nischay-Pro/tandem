package app.tandemforactual.android

import app.tandemforactual.ui.core.session.DeviceCredentialStore
import app.tandemforactual.ui.core.session.LostDeviceCredentialException

internal const val LOST_SIGN_IN_TOLD = "backgroundLostSignInTold"

/** The sign-in background sync uses. One that can no longer be read is reported by [tell] once, until one reads again. */
internal suspend fun backgroundSignIn(
    credentials: DeviceCredentialStore,
    told: Boolean,
    markTold: suspend (Boolean) -> Unit,
    tell: () -> Boolean,
): String? =
    try {
        credentials.read().also { if (told) markTold(false) }
    } catch (_: LostDeviceCredentialException) {
        if (!told && tell()) markTold(true)
        null
    }
