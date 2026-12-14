package app.tandemforactual.android.watch

import android.companion.CompanionDeviceManager
import android.companion.ObservingDevicePresenceRequest
import android.content.Context
import android.os.Build
import androidx.annotation.RequiresApi

/**
 * Asks Android to bind [WatchCompanionService] whenever a device associated with Tandem is near, on Android 16 and later
 * where presence is observed by association. Tandem doesn't create associations, so this only acts on ones that exist.
 */
internal fun observeNearbyWatches(context: Context) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.BAKLAVA) return
    val manager = context.getSystemService(CompanionDeviceManager::class.java) ?: return
    try {
        manager.myAssociations.forEach { observe(manager, it.id) }
    } catch (_: SecurityException) {
        return
    } catch (_: IllegalArgumentException) {
        return
    }
}

@RequiresApi(Build.VERSION_CODES.BAKLAVA)
private fun observe(
    manager: CompanionDeviceManager,
    associationId: Int,
) {
    manager.startObservingDevicePresence(ObservingDevicePresenceRequest.Builder().setAssociationId(associationId).build())
}
