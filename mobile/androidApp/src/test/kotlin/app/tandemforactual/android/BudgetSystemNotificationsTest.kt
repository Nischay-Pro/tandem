package app.tandemforactual.android

import android.app.NotificationManager
import app.tandemforactual.data.store.AlertKind
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BudgetSystemNotificationsTest {
    @Test
    fun aBlockedAppOrNotificationChannelIsReportedAsOff() {
        assertFalse(
            deliveryAllowedBySystem(
                appNotificationsEnabled = false,
                channelImportance = NotificationManager.IMPORTANCE_DEFAULT,
            ),
        )
        assertFalse(
            deliveryAllowedBySystem(
                appNotificationsEnabled = true,
                channelImportance = NotificationManager.IMPORTANCE_NONE,
            ),
        )
    }

    @Test
    fun anEnabledOrNotYetCreatedChannelFollowsAppPermission() {
        assertTrue(
            deliveryAllowedBySystem(
                appNotificationsEnabled = true,
                channelImportance = NotificationManager.IMPORTANCE_DEFAULT,
            ),
        )
        assertTrue(deliveryAllowedBySystem(appNotificationsEnabled = true, channelImportance = null))
        assertFalse(deliveryAllowedBySystem(appNotificationsEnabled = false, channelImportance = null))
    }

    @Test
    fun progressNeverReplacesABudgetAlert() {
        val alerts = AlertKind.entries.map { BudgetSystemNotifications.LOCAL_ALERT_BASE_ID + it.ordinal }
        BackgroundWork.entries.forEach { assertFalse(it.notificationId in alerts) }
    }
}
