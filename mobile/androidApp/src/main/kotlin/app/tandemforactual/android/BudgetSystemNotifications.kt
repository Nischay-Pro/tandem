package app.tandemforactual.android

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.net.toUri
import app.tandemforactual.data.store.AlertKind
import app.tandemforactual.data.store.LocalAlert
import app.tandemforactual.ui.app.QuickAction
import app.tandemforactual.ui.app.target
import app.tandemforactual.ui.core.session.ReadOnlyAlert

private const val CHANNEL_ID = "tandem-budget-alerts"

internal object BudgetSystemNotifications {
    private const val SYNC_FAILURE_ID = 4101
    private const val CONFLICT_ID = 4102
    private const val REJECTED_ID = 4103
    private const val SIGN_IN_REQUIRED_ID = 4104
    private const val OVERSPENDING_ID = 4105
    internal const val READ_ONLY_ID = 4106
    internal const val LOCAL_ALERT_BASE_ID = 4200

    fun initialize(context: Context) {
        val applicationContext = context.applicationContext
        applicationContext.getSystemService(NotificationManager::class.java)?.let { createChannel(applicationContext, it) }
    }

    fun notificationsEnabled(context: Context): Boolean {
        val manager = context.applicationContext.getSystemService(NotificationManager::class.java) ?: return false
        return notificationsEnabled(manager)
    }

    fun syncFailed(context: Context) {
        show(
            context,
            SYNC_FAILURE_ID,
            context.getString(R.string.notification_sync_failed_title),
            context.getString(R.string.notification_sync_failed),
            AlertKind.SYNC_FAILURE.target.link,
        )
    }

    fun updateRequired(context: Context) {
        show(
            context,
            SYNC_FAILURE_ID,
            context.getString(R.string.notification_update_required_title),
            context.getString(R.string.notification_update_required),
            AlertKind.SYNC_FAILURE.target.link,
        )
    }

    fun bankSyncFailed(context: Context) {
        show(
            context,
            SYNC_FAILURE_ID,
            context.getString(R.string.notification_bank_sync_failed_title),
            context.getString(R.string.notification_bank_sync_failed),
            AlertKind.BANK_SYNC_FAILURE.target.link,
        )
    }

    fun signInRequired(context: Context) {
        show(
            context,
            SIGN_IN_REQUIRED_ID,
            context.getString(R.string.notification_sign_in_title),
            context.getString(R.string.notification_sign_in),
        )
    }

    fun conflicts(
        context: Context,
        count: Int,
    ) {
        if (count <= 0) return
        show(
            context,
            CONFLICT_ID,
            context.getString(R.string.notification_conflicts_title),
            context.resources.getQuantityString(R.plurals.notification_conflicts, count, count),
            AlertKind.NEEDS_REVIEW.target.link,
        )
    }

    fun rejected(
        context: Context,
        count: Int,
    ) {
        if (count <= 0) return
        show(
            context,
            REJECTED_ID,
            context.getString(R.string.notification_rejected_title),
            context.resources.getQuantityString(R.plurals.notification_rejected, count, count),
            AlertKind.REJECTED_EDIT.target.link,
        )
    }

    fun overspending(
        context: Context,
        message: String?,
    ) {
        if (message == null) return
        val title = context.getString(R.string.notification_over_budget_title)
        show(context, OVERSPENDING_ID, title, message, AlertKind.OVERSPENDING.target.link)
    }

    /** The one read-only notice, updated in place; tapping it opens the read-only setting. */
    fun readOnly(
        context: Context,
        alert: ReadOnlyAlert,
    ) {
        show(context, READ_ONLY_ID, alert.title, alert.message, QuickAction.READ_ONLY.link)
    }

    /** The notification ids of every budget alert, so one budget's can leave the tray when another is opened. */
    val budgetAlertIds: List<Int> =
        (SYNC_FAILURE_ID..OVERSPENDING_ID).toList() + AlertKind.entries.map { LOCAL_ALERT_BASE_ID + it.ordinal }

    /** Posts a policy-checked alert; each kind replaces its own earlier notification. */
    fun post(
        context: Context,
        alert: LocalAlert,
    ) {
        show(context, LOCAL_ALERT_BASE_ID + alert.kind.ordinal, alert.title, alert.message, alert.kind.target.link)
    }
}

private const val CAPTURE_FAILED_BASE_ID = 1_000_000
private const val CAPTURE_ID_MASK = 0xFFFFF

/** One notice per payment read from a notification that couldn't be saved, so a later one doesn't replace it. */
internal fun postCaptureFailed(
    context: Context,
    text: String,
    message: String,
) {
    val title = context.getString(R.string.notification_capture_failed_title)
    show(context, CAPTURE_FAILED_BASE_ID + (text.hashCode() and CAPTURE_ID_MASK), title, message)
}

internal fun deliveryAllowedBySystem(
    appNotificationsEnabled: Boolean,
    channelImportance: Int?,
): Boolean = appNotificationsEnabled && channelImportance != NotificationManager.IMPORTANCE_NONE

private fun notificationsEnabled(manager: NotificationManager): Boolean {
    val channelImportance = manager.getNotificationChannel(CHANNEL_ID)?.importance
    return deliveryAllowedBySystem(manager.areNotificationsEnabled(), channelImportance)
}

private fun show(
    context: Context,
    notificationId: Int,
    title: String,
    message: String,
    link: String? = null,
) {
    val applicationContext = context.applicationContext
    val manager = applicationContext.getSystemService(NotificationManager::class.java)
    if (manager != null && notificationsEnabled(manager) && !postPermissionDenied(applicationContext)) {
        createChannel(applicationContext, manager)
        manager.notify(notificationId, alertNotification(applicationContext, notificationId, title, message, link))
    }
}

private fun postPermissionDenied(context: Context): Boolean =
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED

private fun alertNotification(
    applicationContext: Context,
    notificationId: Int,
    title: String,
    message: String,
    link: String?,
): Notification {
    val openApp =
        PendingIntent.getActivity(
            applicationContext,
            notificationId,
            Intent(applicationContext, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                if (link != null) {
                    action = Intent.ACTION_VIEW
                    data = link.toUri()
                }
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    return Notification
        .Builder(applicationContext, CHANNEL_ID)
        .setSmallIcon(R.drawable.ic_tandem_notification)
        .setContentTitle(title)
        .setContentText(message)
        .setStyle(Notification.BigTextStyle().bigText(message))
        .setContentIntent(openApp)
        .setAutoCancel(true)
        .setOnlyAlertOnce(true)
        .setVisibility(Notification.VISIBILITY_PRIVATE)
        .setPublicVersion(
            Notification
                .Builder(applicationContext, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_tandem_notification)
                .setContentTitle(applicationContext.getString(R.string.notification_channel_budget))
                .setContentText(applicationContext.getString(R.string.notification_hidden_details))
                .build(),
        ).build()
}

private fun createChannel(
    context: Context,
    manager: NotificationManager,
) {
    val name = context.getString(R.string.notification_channel_budget)
    manager.createNotificationChannel(
        NotificationChannel(CHANNEL_ID, name, NotificationManager.IMPORTANCE_DEFAULT).apply {
            description = context.getString(R.string.notification_channel_budget_description)
        },
    )
}
