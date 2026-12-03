@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.core.platform

import android.net.ConnectivityManager
import android.net.Network
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalContext

@Composable
internal actual fun DeviceConnectivityMonitor() {
    val context = LocalContext.current.applicationContext
    DisposableEffect(context) {
        val manager = context.getSystemService(ConnectivityManager::class.java) ?: return@DisposableEffect onDispose {}
        DeviceConnectivity.report(manager.activeNetwork != null)
        val callback =
            object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    DeviceConnectivity.report(true)
                }

                override fun onLost(network: Network) {
                    DeviceConnectivity.report(false)
                }
            }
        manager.registerDefaultNetworkCallback(callback)
        onDispose {
            manager.unregisterNetworkCallback(callback)
            DeviceConnectivity.report(null)
        }
    }
}
