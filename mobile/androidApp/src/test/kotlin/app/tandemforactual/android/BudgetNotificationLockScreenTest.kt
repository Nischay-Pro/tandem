package app.tandemforactual.android

import android.Manifest
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import app.tandemforactual.data.store.AlertKind
import app.tandemforactual.data.store.LocalAlert
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class BudgetNotificationLockScreenTest {
    private val context: Context = RuntimeEnvironment.getApplication()

    @Test
    fun theLockScreenVersionNamesNoBillOrPayee() {
        shadowOf(context as Application).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)

        BudgetSystemNotifications.post(context, LocalAlert(AlertKind.UPCOMING_BILLS, "Rent to Acme Lettings", "Due today"))

        val notification = shadowOf(context.getSystemService(NotificationManager::class.java)).allNotifications.single()
        assertEquals("Rent to Acme Lettings", notification.extras.getString(Notification.EXTRA_TITLE))
        val public = checkNotNull(notification.publicVersion)
        assertEquals(context.getString(R.string.notification_channel_budget), public.extras.getString(Notification.EXTRA_TITLE))
        assertEquals(context.getString(R.string.notification_hidden_details), public.extras.getString(Notification.EXTRA_TEXT))
    }
}
