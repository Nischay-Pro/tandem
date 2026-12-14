package app.tandemforactual.ui.core.platform

import androidx.compose.runtime.Composable

@Composable
internal actual fun rememberNearbyDevicesAccess(): NearbyDevicesAccess = NearbyDevicesAccess(NearbyDevicesStatus.ALLOWED) {}
