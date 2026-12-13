package app.tandemforactual.android

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.annotation.StringRes
import androidx.core.app.NotificationCompat

/** Whether an activity is on screen, so background work only notifies when Tandem isn't open. */
internal object AppVisibility {
    @Volatile var visible = false
}

/** What kind of background work is running, each with its own notification channel. */
internal enum class BackgroundWork(
    val channelId: String,
    @param:StringRes val channelName: Int,
    @param:StringRes val channelDescription: Int,
    val notificationId: Int,
) {
    BACKUP(
        "tandem-backups",
        R.string.notification_channel_backups,
        R.string.notification_channel_backups_description,
        notificationId = 4_301,
    ),
    SYNC(
        "tandem-background-sync",
        R.string.notification_channel_background_sync,
        R.string.notification_channel_background_sync_description,
        notificationId = 4_302,
    ),
}

/** An ongoing progress notification for work running while Tandem isn't open; nothing shows when the app is on screen. */
internal class BackgroundWorkProgress(
    private val context: Context,
    private val work: BackgroundWork,
) {
    private val manager = context.getSystemService(NotificationManager::class.java)

    /** Shows [title] with a bar at [percent], or an indeterminate bar when it is null. */
    fun show(
        @StringRes title: Int,
        percent: Int? = null,
    ) {
        val manager = manager ?: return
        when {
            AppVisibility.visible || !manager.areNotificationsEnabled() -> clear()
            !permissionDenied() -> post(manager, title, percent)
        }
    }

    private fun permissionDenied(): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED

    private fun post(
        manager: NotificationManager,
        @StringRes title: Int,
        percent: Int?,
    ) {
        manager.createNotificationChannel(
            NotificationChannel(work.channelId, context.getString(work.channelName), NotificationManager.IMPORTANCE_LOW).apply {
                description = context.getString(work.channelDescription)
            },
        )
        manager.notify(
            work.notificationId,
            NotificationCompat
                .Builder(context, work.channelId)
                .setSmallIcon(R.drawable.ic_tandem_notification)
                .setContentTitle(context.getString(title))
                .setProgress(PROGRESS_MAX, percent ?: 0, percent == null || percent == 0)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setSilent(true)
                .build(),
        )
    }

    fun clear() {
        manager?.cancel(work.notificationId)
    }
}

private const val PROGRESS_MAX = 100
