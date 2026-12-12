@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.core.platform

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

internal enum class CameraAccessStatus {
    ALLOWED,

    /** Not asked yet, so asking shows the system prompt. */
    ASK,

    /** Turned down; only the system settings can allow it now. */
    DENIED,

    /** This device has no camera Tandem can use. */
    UNAVAILABLE,
}

/** Whether Tandem may use the camera, and [request] to ask, or to open the system settings once it was turned down. */
internal class CameraAccess(
    val status: CameraAccessStatus,
    val request: () -> Unit,
)

/** Camera access, asked for only when [CameraAccess.request] runs. */
@Composable
internal expect fun rememberCameraAccess(): CameraAccess

/** The live camera, reporting the text of each QR code it reads; [onUnavailable] runs when the camera can't start. */
@Composable
internal expect fun QrCodeCamera(
    onCode: (String) -> Unit,
    onUnavailable: () -> Unit,
    modifier: Modifier,
)

/** Turns the screen up to full brightness while this is shown, so another device's camera reads it easily. */
@Composable
internal expect fun FullBrightness()
