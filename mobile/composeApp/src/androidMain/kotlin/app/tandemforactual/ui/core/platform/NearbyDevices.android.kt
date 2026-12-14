package app.tandemforactual.ui.core.platform

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalWindowInfo

/**
 * Nearby devices for linking a watch. It counts as turned down for good, and sends the person to App info, only when
 * Android stops showing the rationale after a refusal, or answers a request without showing its dialog at all. Then the
 * first tap goes straight to App info. A dialog that is only dismissed never counts, and taps while a request is open
 * are ignored.
 */
@Composable
internal actual fun rememberNearbyDevicesAccess(): NearbyDevicesAccess {
    val context = LocalContext.current
    val focused = LocalWindowInfo.current.isWindowFocused
    var refused by rememberSaveable { mutableStateOf(false) }
    var asking by rememberSaveable { mutableStateOf(false) }
    var dialogShown by rememberSaveable { mutableStateOf(false) }
    var rationaleBefore by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(asking, focused) { if (asking && !focused) dialogShown = true }
    val granted =
        remember(context, focused, refused) {
            Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
                context.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
        }
    val rationale = { context.findActivity()?.shouldShowRequestPermissionRationale(Manifest.permission.BLUETOOTH_CONNECT) == true }
    val launcher =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed ->
            asking = false
            refused = refusedForGood(allowed, dialogShown, rationaleBefore, rationale())
            if (refused && !dialogShown) openAppInfo(context)
        }
    val status =
        when {
            granted -> NearbyDevicesStatus.ALLOWED
            refused -> NearbyDevicesStatus.DENIED
            else -> NearbyDevicesStatus.ASK
        }
    return NearbyDevicesAccess(status) {
        if (!asking) {
            when {
                status == NearbyDevicesStatus.DENIED -> {
                    openAppInfo(context)
                }

                Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
                    rationaleBefore = rationale()
                    dialogShown = false
                    asking = true
                    launcher.launch(Manifest.permission.BLUETOOTH_CONNECT)
                }
            }
        }
    }
}

/**
 * Whether a Nearby devices request was turned down for good: Android answered without showing its dialog, or stopped
 * showing the rationale after this refusal. A dismissed dialog changes neither, so it never counts.
 */
internal fun refusedForGood(
    allowed: Boolean,
    dialogShown: Boolean,
    rationaleBefore: Boolean,
    rationaleAfter: Boolean,
): Boolean = !allowed && !rationaleAfter && (!dialogShown || rationaleBefore)
