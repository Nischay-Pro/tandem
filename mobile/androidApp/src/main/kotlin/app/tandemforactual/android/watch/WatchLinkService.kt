package app.tandemforactual.android.watch

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.companion.CompanionDeviceService
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.annotation.RequiresApi
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import app.tandemforactual.android.R

/**
 * On Android 12 and later, bound by the system while an associated watch whose presence Tandem observes is nearby; the
 * phone listens for watches for as long as the binding lasts. A new link starts that observation for existing
 * associations.
 */
@RequiresApi(Build.VERSION_CODES.S)
class WatchCompanionService : CompanionDeviceService() {
    override fun onCreate() {
        super.onCreate()
        WatchLinkHost.hold(this, WatchLinkHolder.NEARBY_WATCH)
    }

    override fun onDestroy() {
        WatchLinkHost.release(WatchLinkHolder.NEARBY_WATCH)
        super.onDestroy()
    }

    @Deprecated("Android 12 requires it; the binding itself tracks presence.")
    override fun onDeviceAppeared(address: String) = Unit

    @Deprecated("Android 12 requires it; the binding itself tracks presence.")
    override fun onDeviceDisappeared(address: String) = Unit
}

/** Keeps the phone listening for linked watches under a silent notification, and stops itself when none is linked. */
class WatchLinkService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int,
    ): Int {
        if (!enterForeground()) {
            stopSelf(startId)
            return START_NOT_STICKY
        }
        WatchLinkHost.hold(this, WatchLinkHolder.FOREGROUND)
        WatchLinkHost.stopWhenUnlinked(this)
        return START_STICKY
    }

    override fun onDestroy() {
        WatchLinkHost.release(WatchLinkHolder.FOREGROUND)
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        super.onDestroy()
    }

    private fun enterForeground(): Boolean {
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE else 0
        return try {
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification(), type)
            true
        } catch (_: SecurityException) {
            false
        } catch (_: IllegalStateException) {
            false
        }
    }

    private fun notification(): Notification {
        getSystemService(NotificationManager::class.java)?.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, getString(R.string.notification_channel_watch), NotificationManager.IMPORTANCE_MIN).apply {
                description = getString(R.string.notification_channel_watch_description)
                setShowBadge(false)
            },
        )
        return NotificationCompat
            .Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_tandem_notification)
            .setContentTitle(getString(R.string.notification_watch_link))
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setOngoing(true)
            .setSilent(true)
            .build()
    }
}

/** Starts [WatchLinkService], unless Android won't let it connect to the watch or start from the background. */
internal fun startWatchLinkService(context: Context) {
    if (!hasBluetoothConnectPermission(context)) return
    try {
        ContextCompat.startForegroundService(context, Intent(context, WatchLinkService::class.java))
    } catch (_: IllegalStateException) {
        return
    }
}

/** Stops [WatchLinkService] and its notification, if it runs. */
internal fun stopWatchLinkService(context: Context) {
    context.stopService(Intent(context, WatchLinkService::class.java))
}

private const val CHANNEL_ID = "tandem-watch-link"
private const val NOTIFICATION_ID = 4_303
