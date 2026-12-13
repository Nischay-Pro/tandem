package app.tandemforactual.android.capture

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Hands payment notifications from the apps the person picked to [NotificationCaptures]. Only enabled while capture is
 * on in Settings; the notification's text is read in memory and never stored.
 */
class PaymentNotificationListener : NotificationListenerService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO + CoroutineExceptionHandler { _, _ -> })

    override fun onNotificationPosted(notification: StatusBarNotification) {
        val ignored =
            notification.packageName == packageName ||
                notification.notification.flags and (Notification.FLAG_GROUP_SUMMARY or Notification.FLAG_ONGOING_EVENT) != 0
        val text = if (ignored) null else notificationText(notification.notification)
        if (text != null) {
            val source = notification.packageName
            scope.launch { NotificationCaptures.capture(applicationContext, source, text) }
        }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}

/** The title and body a person sees, with each line of an inbox-style notification; null when there's no text. */
internal fun notificationText(notification: Notification): String? {
    val extras = notification.extras ?: return null
    val title = extras.getCharSequence(Notification.EXTRA_TITLE)
    val body = extras.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: extras.getCharSequence(Notification.EXTRA_TEXT)
    val lines = extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES).orEmpty().toList()
    return (listOfNotNull(title, body) + lines)
        .map { it.toString().trim() }
        .filter(String::isNotEmpty)
        .distinct()
        .joinToString("\n")
        .takeIf(String::isNotEmpty)
}
