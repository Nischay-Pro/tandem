@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.core.platform

import android.Manifest
import android.app.Activity
import android.app.ActivityManager
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalWindowInfo
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.permissions_background_reason_android
import org.jetbrains.compose.resources.StringResource

@Composable
internal actual fun rememberDeviceAccess(homeNetwork: Boolean): DeviceAccessState {
    val context = LocalContext.current
    val focused = LocalWindowInfo.current.isWindowFocused
    var answers by remember { mutableIntStateOf(0) }
    val allowed = remember(context, homeNetwork, focused, answers) { androidDeviceAccess(context, homeNetwork) }
    val backgroundBlocked = remember(context, focused) { backgroundRestricted(context) }
    val launcher =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            answers++
            val activity = context.findActivity()
            if (!granted && activity?.shouldShowRequestPermissionRationale(LOCAL_NETWORK) == false) openAppInfo(context)
        }
    return DeviceAccessState(allowed, backgroundBlocked) { access ->
        when (access) {
            DeviceAccess.LOCAL_NETWORK -> launcher.launch(LOCAL_NETWORK)
            DeviceAccess.BACKGROUND -> openAppInfo(context)
        }
    }
}

internal actual val backgroundAccessReason: StringResource = Res.string.permissions_background_reason_android

private fun androidDeviceAccess(
    context: Context,
    homeNetwork: Boolean,
): Map<DeviceAccess, Boolean> =
    buildMap {
        if (homeNetwork && Build.VERSION.SDK_INT >= Build.VERSION_CODES.CINNAMON_BUN) {
            put(DeviceAccess.LOCAL_NETWORK, context.checkSelfPermission(LOCAL_NETWORK) == PackageManager.PERMISSION_GRANTED)
        }
        context.getSystemService(PowerManager::class.java)?.let { power ->
            put(DeviceAccess.BACKGROUND, power.isIgnoringBatteryOptimizations(context.packageName))
        }
    }

/** Whether battery use is set to Restricted, which stops scheduled work altogether. */
private fun backgroundRestricted(context: Context): Boolean =
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.P &&
        context.getSystemService(ActivityManager::class.java)?.isBackgroundRestricted == true

internal fun openAppInfo(context: Context) {
    val intent =
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
            .apply { if (context.findActivity() == null) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
    runCatching { context.startActivity(intent) }
}

internal tailrec fun Context.findActivity(): Activity? =
    when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext.findActivity()
        else -> null
    }

private const val LOCAL_NETWORK = Manifest.permission.ACCESS_LOCAL_NETWORK
