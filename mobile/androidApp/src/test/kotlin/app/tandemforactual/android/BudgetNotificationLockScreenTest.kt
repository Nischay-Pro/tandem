package app.tandemforactual.android

import android.Manifest
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import app.tandemforactual.data.store.AlertKind
import app.tandemforactual.data.store.LocalAlert
import app.tandemforactual.ui.app.target
import app.tandemforactual.ui.core.session.ReadOnlyAlert
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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

    private fun tapLinkOfOnlyNotification(): String? {
        val notification = shadowOf(context.getSystemService(NotificationManager::class.java)).allNotifications.single()
        return shadowOf(notification.contentIntent).savedIntent.dataString
    }

    @Test
    fun everyAlertKindOpensItsScreenWhenTapped() {
        shadowOf(context as Application).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val manager = context.getSystemService(NotificationManager::class.java)

        AlertKind.entries.forEach { kind ->
            manager.cancelAll()
            BudgetSystemNotifications.post(context, LocalAlert(kind, "Title", "Message"))
            assertEquals(kind.name, kind.target.link, tapLinkOfOnlyNotification())
        }
    }

    @Test
    fun syncProblemsAndReviewsOpenTheirScreensToo() {
        shadowOf(context as Application).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val manager = context.getSystemService(NotificationManager::class.java)
        val expected =
            listOf<Pair<(Context) -> Unit, AlertKind?>>(
                { c: Context -> BudgetSystemNotifications.syncFailed(c) } to AlertKind.SYNC_FAILURE,
                { c: Context -> BudgetSystemNotifications.updateRequired(c) } to AlertKind.SYNC_FAILURE,
                { c: Context -> BudgetSystemNotifications.bankSyncFailed(c) } to AlertKind.BANK_SYNC_FAILURE,
                { c: Context -> BudgetSystemNotifications.conflicts(c, 2) } to AlertKind.NEEDS_REVIEW,
                { c: Context -> BudgetSystemNotifications.rejected(c, 1) } to AlertKind.REJECTED_EDIT,
                { c: Context -> BudgetSystemNotifications.overspending(c, "Over budget") } to AlertKind.OVERSPENDING,
                { c: Context -> BudgetSystemNotifications.signInRequired(c) } to null,
            )

        expected.forEach { (post, kind) ->
            manager.cancelAll()
            post(context)
            val link = tapLinkOfOnlyNotification()
            if (kind == null) assertNull(link) else assertEquals(kind.target.link, link)
        }
    }

    @Test
    fun cancellingAlertsClearsEveryBudgetAlertAndKeepsOtherNotifications() {
        shadowOf(context as Application).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        BudgetSystemNotifications.syncFailed(context)
        BudgetSystemNotifications.overspending(context, "Groceries is over")
        BudgetSystemNotifications.readOnly(context, ReadOnlyAlert("Read-only", "Edits wait"))
        AlertKind.entries.forEach { BudgetSystemNotifications.post(context, LocalAlert(it, "Title", "Message")) }
        val manager = context.getSystemService(NotificationManager::class.java)

        cancelBudgetAlerts(context)

        assertEquals(listOf(BudgetSystemNotifications.READ_ONLY_ID), manager.activeNotifications.map { it.id })
    }
}
