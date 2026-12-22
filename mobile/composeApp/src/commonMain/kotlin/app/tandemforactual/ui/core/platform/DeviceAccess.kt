@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.core.platform

import androidx.compose.runtime.Composable
import app.tandemforactual.api.client.isLocalHttpHost
import org.jetbrains.compose.resources.StringResource

/** System settings besides notifications that decide whether Tandem can reach a home server or run in the background. */
internal enum class DeviceAccess {
    LOCAL_NETWORK,
    BACKGROUND,
}

/**
 * The access this device can be asked about, each with whether it's allowed now, and a way to ask or open its setting;
 * [backgroundBlocked] when the system won't run Tandem in the background at all.
 */
internal class DeviceAccessState(
    val allowed: Map<DeviceAccess, Boolean>,
    val backgroundBlocked: Boolean,
    val request: (DeviceAccess) -> Unit,
)

/** Reads [DeviceAccessState] again whenever Tandem comes back to the front; local network only counts on [homeNetwork]. */
@Composable
internal expect fun rememberDeviceAccess(homeNetwork: Boolean): DeviceAccessState

/** How this platform's background setting is turned on, in a line. */
internal expect val backgroundAccessReason: StringResource

/** Whether [address] points at this network rather than the internet, which is when local network access matters. */
internal fun onHomeNetwork(address: String): Boolean {
    val authority =
        address
            .trim()
            .substringAfter("://")
            .substringBefore('/')
            .substringBefore('?')
            .substringBefore('#')
            .substringAfter('@')
    val host = if (authority.startsWith("[")) authority.substringBefore(']') + "]" else authority.substringBefore(':')
    return host.isNotBlank() && (isLocalHttpHost(host) || host.lowercase().removeSuffix(".").endsWith(".local"))
}
