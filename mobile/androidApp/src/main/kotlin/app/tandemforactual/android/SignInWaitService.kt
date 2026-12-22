package app.tandemforactual.android

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import app.tandemforactual.ui.core.session.OpenIdReturns
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Keeps Tandem running while someone signs in with OpenID in the browser. Through Android 13 another app may end one in
 * the background, and could then take the address the answer comes to. Since Android 14 the system freezes an app about a
 * minute after another one covers it, and stops this service after three minutes; from then on the sign-in finishes when
 * Tandem is opened again.
 */
class SignInWaitService : Service() {
    private val scope = MainScope()

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int,
    ): Int {
        if (enterForeground()) {
            scope.launch {
                OpenIdReturns.awaitIdle()
                stopSelf(startId)
            }
        } else {
            stopSelf(startId)
        }
        return START_NOT_STICKY
    }

    override fun onTimeout(startId: Int) {
        stopSelf()
    }

    override fun onDestroy() {
        scope.cancel()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        super.onDestroy()
    }

    private fun enterForeground(): Boolean {
        val shortService = Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE
        val type = if (shortService) ServiceInfo.FOREGROUND_SERVICE_TYPE_SHORT_SERVICE else 0
        return try {
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification(), type)
            true
        } catch (_: IllegalStateException) {
            false
        }
    }

    private fun notification(): Notification {
        getSystemService(NotificationManager::class.java)?.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, getString(R.string.notification_channel_sign_in), NotificationManager.IMPORTANCE_MIN).apply {
                description = getString(R.string.notification_channel_sign_in_description)
                setShowBadge(false)
            },
        )
        return NotificationCompat
            .Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_tandem_notification)
            .setContentTitle(getString(R.string.notification_sign_in_waiting))
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setOngoing(true)
            .setSilent(true)
            .build()
    }
}

/** Starts [SignInWaitService]; when the system refuses, the sign-in goes on without it. */
internal fun startSignInWaitService(context: Context) {
    try {
        ContextCompat.startForegroundService(context, Intent(context, SignInWaitService::class.java))
    } catch (_: IllegalStateException) {
        return
    }
}

private const val CHANNEL_ID = "tandem-sign-in"
private const val NOTIFICATION_ID = 4_304
