package app.tandemforactual.ui.core.state

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.tandemforactual.data.store.NotificationPolicy
import app.tandemforactual.data.store.QuietHours
import app.tandemforactual.ui.core.platform.APP_ICON_BADGE_PREFERENCE

/** The alert switches and limits under Settings → Notifications, saved with the app's settings. */
internal interface NotificationSettings {
    var syncReminders: Boolean
    var conflictReviewAlerts: Boolean
    var rejectedEditAlerts: Boolean
    var overspendingAlerts: Boolean
    var uncategorizedAlerts: Boolean

    /** Whether the app icon counts transactions that need a category or approval, where the platform can. */
    var appIconBadge: Boolean
    var bankSyncAlerts: Boolean
    var upcomingBillAlerts: Boolean

    /** Whether a bill due today breaks through Focus, where the platform allows it. */
    var timeSensitiveBillAlerts: Boolean
    var cardDueAlerts: Boolean
    var largeTransactionAlerts: Boolean
    var priceRiseAlerts: Boolean

    /** Whether edits another device made to the budget are announced after a background sync. */
    var otherDeviceChangeAlerts: Boolean

    /** Whether removing old receipt photos to keep within their settings is announced. */
    var receiptPhotoAlerts: Boolean
    var quietHours: String
    var largeTransactionMinor: Long
    var billLeadDays: Int
    var encryptedAlertDetails: Boolean
}

internal class NotificationSettingsState : NotificationSettings {
    override var syncReminders by mutableStateOf(false)
    override var conflictReviewAlerts by mutableStateOf(false)
    override var rejectedEditAlerts by mutableStateOf(false)
    override var overspendingAlerts by mutableStateOf(false)
    override var uncategorizedAlerts by mutableStateOf(false)
    override var appIconBadge by mutableStateOf(false)
    override var bankSyncAlerts by mutableStateOf(false)
    override var upcomingBillAlerts by mutableStateOf(false)
    override var timeSensitiveBillAlerts by mutableStateOf(false)
    override var cardDueAlerts by mutableStateOf(false)
    override var largeTransactionAlerts by mutableStateOf(false)
    override var priceRiseAlerts by mutableStateOf(false)
    override var otherDeviceChangeAlerts by mutableStateOf(false)
    override var receiptPhotoAlerts by mutableStateOf(false)
    override var quietHours by mutableStateOf("")
    override var largeTransactionMinor by mutableStateOf(NotificationPolicy.DEFAULT_LARGE_TRANSACTION_MINOR)
    override var billLeadDays by mutableStateOf(NotificationPolicy.DEFAULT_BILL_LEAD_DAYS)
    override var encryptedAlertDetails by mutableStateOf(false)
}

internal fun NotificationSettings.notificationPreferences(): Map<String, String> =
    mapOf(
        "syncReminders" to syncReminders.toString(),
        "conflictReviewAlerts" to conflictReviewAlerts.toString(),
        "rejectedEditAlerts" to rejectedEditAlerts.toString(),
        "overspendingAlerts" to overspendingAlerts.toString(),
        "uncategorizedAlerts" to uncategorizedAlerts.toString(),
        APP_ICON_BADGE_PREFERENCE to appIconBadge.toString(),
        "bankSyncAlerts" to bankSyncAlerts.toString(),
        "upcomingBillAlerts" to upcomingBillAlerts.toString(),
        "cardDueAlerts" to cardDueAlerts.toString(),
        "largeTransactionAlerts" to largeTransactionAlerts.toString(),
        "priceRiseAlerts" to priceRiseAlerts.toString(),
        "otherDeviceChangeAlerts" to otherDeviceChangeAlerts.toString(),
        "receiptPhotoAlerts" to receiptPhotoAlerts.toString(),
        NotificationPolicy.QUIET_HOURS to quietHours,
        NotificationPolicy.LARGE_TRANSACTION_MINOR to largeTransactionMinor.toString(),
        NotificationPolicy.BILL_LEAD_DAYS to billLeadDays.toString(),
        NotificationPolicy.ENCRYPTED_DETAILS to encryptedAlertDetails.toString(),
        NotificationPolicy.TIME_SENSITIVE_BILLS to timeSensitiveBillAlerts.toString(),
    )

internal fun NotificationSettings.restoreNotificationSettings(saved: Map<String, String>) {
    val legacyNotifications = saved["notifications"]?.toBooleanStrictOrNull()
    syncReminders = saved["syncReminders"]?.toBooleanStrictOrNull() ?: legacyNotifications ?: syncReminders
    conflictReviewAlerts = saved["conflictReviewAlerts"]?.toBooleanStrictOrNull() ?: legacyNotifications ?: conflictReviewAlerts
    rejectedEditAlerts = saved["rejectedEditAlerts"]?.toBooleanStrictOrNull() ?: legacyNotifications ?: rejectedEditAlerts
    overspendingAlerts = saved["overspendingAlerts"]?.toBooleanStrictOrNull() ?: overspendingAlerts
    uncategorizedAlerts = saved["uncategorizedAlerts"]?.toBooleanStrictOrNull() ?: uncategorizedAlerts
    appIconBadge = saved[APP_ICON_BADGE_PREFERENCE]?.toBooleanStrictOrNull() ?: appIconBadge
    bankSyncAlerts = saved["bankSyncAlerts"]?.toBooleanStrictOrNull() ?: bankSyncAlerts
    upcomingBillAlerts = saved["upcomingBillAlerts"]?.toBooleanStrictOrNull() ?: upcomingBillAlerts
    cardDueAlerts = saved["cardDueAlerts"]?.toBooleanStrictOrNull() ?: cardDueAlerts
    largeTransactionAlerts = saved["largeTransactionAlerts"]?.toBooleanStrictOrNull() ?: largeTransactionAlerts
    priceRiseAlerts = saved["priceRiseAlerts"]?.toBooleanStrictOrNull() ?: priceRiseAlerts
    otherDeviceChangeAlerts = saved["otherDeviceChangeAlerts"]?.toBooleanStrictOrNull() ?: otherDeviceChangeAlerts
    receiptPhotoAlerts = saved["receiptPhotoAlerts"]?.toBooleanStrictOrNull() ?: receiptPhotoAlerts
    quietHours = saved[NotificationPolicy.QUIET_HOURS]?.takeIf { QuietHours.parse(it) != null } ?: quietHours
    largeTransactionMinor =
        saved[NotificationPolicy.LARGE_TRANSACTION_MINOR]?.toLongOrNull()?.takeIf { it > 0 } ?: largeTransactionMinor
    billLeadDays = saved[NotificationPolicy.BILL_LEAD_DAYS]?.toIntOrNull()?.coerceIn(0, 14) ?: billLeadDays
    encryptedAlertDetails = saved[NotificationPolicy.ENCRYPTED_DETAILS]?.toBooleanStrictOrNull() ?: encryptedAlertDetails
    timeSensitiveBillAlerts = saved[NotificationPolicy.TIME_SENSITIVE_BILLS]?.toBooleanStrictOrNull() ?: timeSensitiveBillAlerts
}
