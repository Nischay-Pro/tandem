@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.core.platform

import androidx.compose.runtime.Composable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Whether this device has any network at all, as the platform last reported; null until it has. */
internal object DeviceConnectivity {
    private val mutableOnline = MutableStateFlow<Boolean?>(null)
    val online: StateFlow<Boolean?> = mutableOnline.asStateFlow()
    val isOffline: Boolean get() = mutableOnline.value == false

    fun report(online: Boolean?) {
        mutableOnline.value = online
    }
}

/** Keeps [DeviceConnectivity] current while the app is on screen. */
@Composable
internal expect fun DeviceConnectivityMonitor()
