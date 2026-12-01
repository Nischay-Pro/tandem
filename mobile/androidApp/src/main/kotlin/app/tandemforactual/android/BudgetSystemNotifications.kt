package app.tandemforactual.android

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import app.tandemforactual.data.store.AlertKind
import app.tandemforactual.data.store.LocalAlert
import app.tandemforactual.ui.app.QuickAction

internal object BudgetSystemNotifications {
    private const val CHANNEL_ID = "tandem-budget-alerts"
    private const val SYNC_FAILURE_ID = 4101
    private const val CONFLICT_ID = 4102
    private const val REJECTED_ID = 4103
    private const val SIGN_IN_REQUIRED_ID = 4104
    private const val OVERSPENDING_ID = 4105
    private const val LOCAL_ALERT_BASE_ID = 4200

    fun initialize(context: Context) {
        context.applicationContext.getSystemService(NotificationManager::class.java)?.let(::createChannel)
    }

    fun notificationsEnabled(context: Context): Boolean {
        val manager = context.applicationContext.getSystemService(NotificationManager::class.java) ?: return false
        return notificationsEnabled(manager)
    }

    private fun notificationsEnabled(manager: NotificationManager): Boolean {
        val channelImportance =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                manager.getNotificationChannel(CHANNEL_ID)?.importance
            } else {
                null
            }
        return deliveryAllowedBySystem(manager.areNotificationsEnabled(), channelImportance)
    }

    fun syncFailed(context: Context) {
        show(
            context,
            SYNC_FAILURE_ID,
            "Budget sync needs attention",
            "Tandem couldn’t refresh your budget. Open Tandem and try again.",
        )
    }

    fun signInRequired(context: Context) {
        show(
            context,
            SIGN_IN_REQUIRED_ID,
            "Sign in to Tandem",
            "Sign in again to sync this budget.",
        )
    }

    fun conflicts(
        context: Context,
        count: Int,
    ) {
        if (count <= 0) return
        val noun = if (count == 1) "budget change" else "budget changes"
        val verb = if (count == 1) "needs" else "need"
        show(
            context,
            CONFLICT_ID,
            "Needs review",
            "$count $noun $verb review in Tandem. Open Tandem to choose which version to keep.",
        )
    }

    fun rejected(
        context: Context,
        count: Int,
    ) {
        if (count <= 0) return
        val noun = if (count == 1) "edit" else "edits"
        val verb = if (count == 1) "needs" else "need"
        val review = if (count == 1) "Review the edit" else "Review the edits"
        show(
            context,
            REJECTED_ID,
            "Rejected",
            "$count rejected $noun $verb review. $review in Tandem.",
        )
    }

    fun overspending(
        context: Context,
        message: String?,
    ) {
        if (message == null) return
        show(context, OVERSPENDING_ID, "Over budget", message)
    }

    /** Posts a policy-checked alert; each kind replaces its own earlier notification. */
    fun post(
        context: Context,
        alert: LocalAlert,
    ) {
        val link =
            when (alert.kind) {
                AlertKind.UNCATEGORIZED -> QuickAction.REVIEW_TRANSACTIONS.link
                AlertKind.PRICE_RISE -> QuickAction.SUBSCRIPTIONS.link
                else -> null
            }
        show(context, LOCAL_ALERT_BASE_ID + alert.kind.ordinal, alert.title, alert.message, link)
    }

    private fun show(
        context: Context,
        notificationId: Int,
        title: String,
        message: String,
        link: String? = null,
    ) {
        val applicationContext = context.applicationContext
        val manager = applicationContext.getSystemService(NotificationManager::class.java) ?: return
        if (!notificationsEnabled(manager)) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            applicationContext.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }

        createChannel(manager)
        val openApp =
            PendingIntent.getActivity(
                applicationContext,
                notificationId,
                Intent(applicationContext, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                    if (link != null) {
                        action = Intent.ACTION_VIEW
                        data = Uri.parse(link)
                    }
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        val notification =
            Notification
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
                        .setContentTitle(title)
                        .setContentText("Unlock to see the details.")
                        .build(),
                ).build()
        manager.notify(notificationId, notification)
    }

    private fun createChannel(manager: NotificationManager) {
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "Budget activity", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "Background budget sync and review alerts"
            },
        )
    }
}

internal fun deliveryAllowedBySystem(
    appNotificationsEnabled: Boolean,
    channelImportance: Int?,
): Boolean = appNotificationsEnabled && channelImportance != NotificationManager.IMPORTANCE_NONE
