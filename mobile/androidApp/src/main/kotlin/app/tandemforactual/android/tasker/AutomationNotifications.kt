package app.tandemforactual.android.tasker

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.NotificationManager.IMPORTANCE_LOW
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import app.tandemforactual.android.MainActivity
import app.tandemforactual.android.R
import app.tandemforactual.ui.core.automation.AutomatedTransaction
import app.tandemforactual.ui.core.automation.AutomationTarget
import app.tandemforactual.ui.core.automation.AutomationUndo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Every transaction an automation app adds gets its own notification with Undo. */
internal object AutomationNotifications {
    private const val CHANNEL_ID = "tandem-automation"
    const val EXTRA_BUDGET = "budget"
    const val EXTRA_ENCRYPTED = "encrypted"
    const val EXTRA_TRANSACTION = "transaction"
    const val EXTRA_NOTIFICATION = "notification"

    suspend fun added(
        context: Context,
        target: AutomationTarget,
        added: AutomatedTransaction,
        source: String,
        hideAmounts: Boolean,
        hideNames: Boolean,
    ) {
        val appContext = context.applicationContext
        val manager = appContext.getSystemService(NotificationManager::class.java) ?: return
        if (manager.areNotificationsEnabled() && !postPermissionDenied(appContext)) {
            post(appContext, manager, target, added, source, hideAmounts, hideNames)
        }
    }

    private fun postPermissionDenied(context: Context): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED

    private suspend fun post(
        appContext: Context,
        manager: NotificationManager,
        target: AutomationTarget,
        added: AutomatedTransaction,
        source: String,
        hideAmounts: Boolean,
        hideNames: Boolean,
    ) {
        val channel = NotificationChannel(CHANNEL_ID, appContext.getString(R.string.notification_channel_automation), IMPORTANCE_LOW)
        channel.description = appContext.getString(R.string.notification_channel_automation_description)
        manager.createNotificationChannel(channel)
        val id = added.transactionId.hashCode()
        val undo =
            Intent(appContext, AutomationUndoReceiver::class.java)
                .putExtra(EXTRA_BUDGET, target.budgetId)
                .putExtra(EXTRA_ENCRYPTED, target.encrypted)
                .putExtra(EXTRA_TRANSACTION, added.transactionId)
                .putExtra(EXTRA_NOTIFICATION, id)
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val open =
            Intent(appContext, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val title =
            if (added.sealed) {
                appContext.getString(R.string.notification_automation_saved_title)
            } else {
                added.notificationSummary(hideAmounts, hideNames)
            }
        val text = if (added.sealed) R.string.notification_automation_saved else R.string.notification_automation_added
        val undoLabel = appContext.getString(R.string.notification_undo)
        val notification =
            Notification
                .Builder(appContext, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_tandem_notification)
                .setContentTitle(title)
                .setContentText(appContext.getString(text, source))
                .setContentIntent(PendingIntent.getActivity(appContext, id, open, flags))
                .addAction(Notification.Action.Builder(null, undoLabel, PendingIntent.getBroadcast(appContext, id, undo, flags)).build())
                .setAutoCancel(true)
                .setVisibility(Notification.VISIBILITY_PRIVATE)
                .setPublicVersion(
                    Notification
                        .Builder(appContext, CHANNEL_ID)
                        .setSmallIcon(R.drawable.ic_tandem_notification)
                        .setContentTitle(appContext.getString(R.string.notification_automation_hidden_title))
                        .setContentText(appContext.getString(R.string.notification_hidden_details))
                        .build(),
                ).build()
        manager.notify(id, notification)
    }
}

/** Takes back an automated transaction from its notification. */
class AutomationUndoReceiver : BroadcastReceiver() {
    override fun onReceive(
        context: Context,
        intent: Intent,
    ) {
        val budgetId = intent.getStringExtra(AutomationNotifications.EXTRA_BUDGET) ?: return
        val transactionId = intent.getStringExtra(AutomationNotifications.EXTRA_TRANSACTION) ?: return
        val target = AutomationTarget(budgetId, intent.getBooleanExtra(AutomationNotifications.EXTRA_ENCRYPTED, false))
        val appContext = context.applicationContext
        appContext
            .getSystemService(
                NotificationManager::class.java,
            )?.cancel(intent.getIntExtra(AutomationNotifications.EXTRA_NOTIFICATION, 0))
        val pending = goAsync()
        scope.launch {
            val message =
                when (runCatching { AutomationCalls.undo(appContext, target, transactionId) }.getOrNull()) {
                    AutomationUndo.REMOVED -> R.string.undo_removed
                    AutomationUndo.DELETING -> R.string.undo_deleting
                    else -> R.string.undo_changed
                }
            withContext(Dispatchers.Main) { Toast.makeText(appContext, message, Toast.LENGTH_LONG).show() }
            pending.finish()
        }
    }

    private companion object {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    }
}
