@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.core.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.permissions_background_reason_ios
import org.jetbrains.compose.resources.StringResource
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSURL
import platform.UIKit.UIApplication
import platform.UIKit.UIApplicationDidBecomeActiveNotification
import platform.UIKit.UIApplicationOpenSettingsURLString
import platform.UIKit.UIBackgroundRefreshStatus

/** Local network has no status to read on iOS, and the system already asked for it when Tandem first reached the server. */
@Composable
internal actual fun rememberDeviceAccess(homeNetwork: Boolean): DeviceAccessState {
    var returns by remember { mutableIntStateOf(0) }
    DisposableEffect(Unit) {
        val observer =
            NSNotificationCenter.defaultCenter.addObserverForName(
                name = UIApplicationDidBecomeActiveNotification,
                `object` = null,
                queue = null,
            ) { _ -> returns++ }
        onDispose { NSNotificationCenter.defaultCenter.removeObserver(observer) }
    }
    val backgroundAllowed =
        remember(returns) {
            UIApplication.sharedApplication.backgroundRefreshStatus == UIBackgroundRefreshStatus.UIBackgroundRefreshStatusAvailable
        }
    return DeviceAccessState(mapOf(DeviceAccess.BACKGROUND to backgroundAllowed), backgroundBlocked = !backgroundAllowed) {
        openAppSettings()
    }
}

internal actual val backgroundAccessReason: StringResource = Res.string.permissions_background_reason_ios

internal fun openAppSettings() {
    val url = NSURL.URLWithString(UIApplicationOpenSettingsURLString) ?: return
    UIApplication.sharedApplication.openURL(url, options = emptyMap<Any?, Any>(), completionHandler = null)
}
