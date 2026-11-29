package app.tandemforactual.android

import android.app.NotificationManager
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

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
}
