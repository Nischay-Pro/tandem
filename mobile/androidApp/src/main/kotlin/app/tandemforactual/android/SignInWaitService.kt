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
import androidx.annotation.RequiresApi
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import app.tandemforactual.ui.core.session.OpenIdReturns
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Keeps Tandem running while someone signs in with OpenID in the browser. Since Android 14 the system freezes an app
 * about a minute after another one covers it, and the browser would then wait for Tandem's answer without end. Runs for
 * the three minutes Android allows; after that the sign-in finishes when Tandem is opened again.
 */
@RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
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

    private fun enterForeground(): Boolean =
        try {
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_SHORT_SERVICE)
            true
        } catch (_: IllegalStateException) {
            false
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
            .setOngoing(true)
            .setSilent(true)
            .build()
    }
}

/** Starts [SignInWaitService] where the system would otherwise freeze the app; a refusal leaves only the wait shorter. */
internal fun startSignInWaitService(context: Context) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return
    try {
        ContextCompat.startForegroundService(context, Intent(context, SignInWaitService::class.java))
    } catch (_: IllegalStateException) {
        return
    }
}

private const val CHANNEL_ID = "tandem-sign-in"
private const val NOTIFICATION_ID = 4_304
