package app.tandemforactual.ui.core.security

import androidx.compose.runtime.staticCompositionLocalOf
import app.tandemforactual.ui.core.session.DeviceCredentialStore
import app.tandemforactual.ui.core.session.EncryptedBudgetVault
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.biometric_any
import app.tandemforactual.ui.generated.resources.biometric_face
import app.tandemforactual.ui.generated.resources.biometric_face_id
import app.tandemforactual.ui.generated.resources.biometric_fingerprint
import app.tandemforactual.ui.generated.resources.biometric_touch_id
import app.tandemforactual.ui.generated.resources.device_auth_locked_out
import app.tandemforactual.ui.generated.resources.device_auth_not_recognized
import app.tandemforactual.ui.generated.resources.device_auth_unavailable
import org.jetbrains.compose.resources.StringResource

/** How a device check ended; only a real failure is worth a message. */
enum class DeviceAuthResult {
    SUCCESS,
    CANCELLED,
    NOT_RECOGNIZED,
    LOCKED_OUT,
    UNAVAILABLE,
}

/** The biometric this device offers, named as its platform names it. */
enum class BiometricKind(
    internal val label: StringResource,
) {
    FACE_ID(Res.string.biometric_face_id),
    TOUCH_ID(Res.string.biometric_touch_id),
    FINGERPRINT(Res.string.biometric_fingerprint),
    FACE(Res.string.biometric_face),
    ANY(Res.string.biometric_any),
}

/** Why a device check failed, or null when it passed or was dismissed. */
internal fun DeviceAuthResult.failureMessage(): StringResource? =
    when (this) {
        DeviceAuthResult.SUCCESS, DeviceAuthResult.CANCELLED -> null
        DeviceAuthResult.NOT_RECOGNIZED -> Res.string.device_auth_not_recognized
        DeviceAuthResult.LOCKED_OUT -> Res.string.device_auth_locked_out
        DeviceAuthResult.UNAVAILABLE -> Res.string.device_auth_unavailable
    }

interface PasswordCheckStore {
    fun rememberPasswordCheck(
        id: String,
        password: String,
    ) = Unit

    fun matchesPasswordCheck(
        id: String,
        password: String,
    ): Boolean? = null

    fun forgetPasswordCheck(id: String) = Unit
}

interface DeviceAuthenticator : PasswordCheckStore {
    fun isAvailable(): Boolean

    fun biometricKind(): BiometricKind = BiometricKind.ANY

    /** Whether [authenticate] may open the system's own PIN screen, whose answer comes only once the app is back. */
    val promptLeavesApp: Boolean get() = false

    fun authenticate(
        title: String,
        onResult: (DeviceAuthResult) -> Unit,
    )

    fun canStoreSecrets(): Boolean = false

    fun hasStoredSecret(id: String): Boolean = false

    /** Saves [secret] behind a biometric check; the result tells a dismissed prompt from a save that failed. */
    fun storeSecret(
        id: String,
        secret: String,
        title: String,
        onResult: (DeviceAuthResult) -> Unit,
    ) = onResult(DeviceAuthResult.UNAVAILABLE)

    fun readSecret(
        id: String,
        title: String,
        onResult: (String?) -> Unit,
    ) = onResult(null)

    fun deleteSecret(id: String) = Unit

    fun deleteAllSecrets() = Unit

    /** Deletes every saved secret and password check, when this device's data is erased. */
    fun eraseAllSecrets() = deleteAllSecrets()
}

internal val LocalDeviceAuthenticator = staticCompositionLocalOf<DeviceAuthenticator?> { null }

internal val LocalBackgroundBudgetKeyStore = staticCompositionLocalOf<DeviceCredentialStore?> { null }

internal val LocalEncryptedBudgetVault = staticCompositionLocalOf<EncryptedBudgetVault?> { null }

internal fun budgetPasswordSecretId(budgetId: String): String = "budget-password:$budgetId"
