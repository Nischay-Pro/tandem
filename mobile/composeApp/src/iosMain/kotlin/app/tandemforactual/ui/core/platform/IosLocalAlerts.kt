package app.tandemforactual.ui.core.platform

import app.tandemforactual.data.store.AlertKind
import app.tandemforactual.data.store.LocalAlert
import app.tandemforactual.ui.core.APP_LINK_PREFIX
import app.tandemforactual.ui.core.session.ReadOnlyAlert
import app.tandemforactual.ui.core.session.ReadOnlyAlerts
import platform.Foundation.setValue
import platform.UserNotifications.UNMutableNotificationContent
import platform.UserNotifications.UNNotificationRequest
import platform.UserNotifications.UNUserNotificationCenter

/** The notification category Swift registers with a Categorize action. */
internal const val UNCATEGORIZED_ALERT_CATEGORY = "tandem-uncategorized"

/** `UNNotificationInterruptionLevel.timeSensitive`. */
private const val TIME_SENSITIVE_LEVEL = 2L

/**
 * Posts a policy-checked alert right away; each kind replaces its own earlier notification. A bill due today breaks
 * through Focus when the person asked for that, and uncategorized alerts offer Categorize.
 */
internal fun postIosLocalAlert(alert: LocalAlert) {
    val content = UNMutableNotificationContent()
    content.setTitle(alert.title)
    content.setBody(alert.message)
    if (alert.urgent) content.setValue(TIME_SENSITIVE_LEVEL, forKey = "interruptionLevel")
    if (alert.kind == AlertKind.UNCATEGORIZED) content.setCategoryIdentifier(UNCATEGORIZED_ALERT_CATEGORY)
    if (alert.kind == AlertKind.PRICE_RISE) content.setUserInfo(mapOf<Any?, Any?>("link" to "${APP_LINK_PREFIX}subscriptions"))
    if (alert.kind == AlertKind.RECEIPT_PHOTOS) content.setUserInfo(mapOf<Any?, Any?>("link" to "${APP_LINK_PREFIX}receipt-photos"))
    val request =
        UNNotificationRequest.requestWithIdentifier(
            "tandem-${alert.kind.name.lowercase()}",
            content,
            null,
        )
    UNUserNotificationCenter.currentNotificationCenter().addNotificationRequest(request, null)
}

/** The one read-only notice, replaced in place; tapping it opens the read-only setting. */
internal fun postIosReadOnlyAlert(alert: ReadOnlyAlert) {
    val content = UNMutableNotificationContent()
    content.setTitle(alert.title)
    content.setBody(alert.message)
    content.setUserInfo(mapOf<Any?, Any?>("link" to "${APP_LINK_PREFIX}read-only"))
    UNUserNotificationCenter.currentNotificationCenter().addNotificationRequest(
        UNNotificationRequest.requestWithIdentifier("tandem-read-only", content, null),
        null,
    )
}

/** Posts the read-only notice after a change from outside the app was refused for read-only. */
internal suspend fun postIosReadOnlyRefusal() {
    runCatching { postIosReadOnlyAlert(ReadOnlyAlerts.refused(iosTandemDatabase)) }
}
