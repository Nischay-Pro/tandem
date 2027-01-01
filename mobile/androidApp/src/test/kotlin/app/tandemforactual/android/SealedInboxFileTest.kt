package app.tandemforactual.android

import android.Manifest
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import androidx.room3.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.inbox.InboxPublicKeys
import app.tandemforactual.ui.core.automation.AutomationTransactionInput
import app.tandemforactual.ui.core.automation.openSealedInbox
import app.tandemforactual.ui.core.automation.sealAutomatedTransaction
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class SealedInboxFileTest {
    private val context: Context = RuntimeEnvironment.getApplication()

    @Test
    fun removingKeepsEveryOtherLineAndAnEmptyInboxIsDeleted(): Unit =
        runBlocking {
            val file = AndroidInboxFile.forBudget(context, "files")
            listOf("a", "b", "c").forEach { file.append(it) }

            file.remove(setOf("b"))
            assertEquals(listOf("a", "c"), file.lines())
            file.append("d")
            assertEquals(listOf("a", "c", "d"), file.lines())

            file.remove(setOf("a", "c", "d"))
            assertEquals(emptyList<String>(), file.lines())
        }

    @Test
    fun aBackgroundSyncKeepsAnEntryItCannotAdd(): Unit =
        runBlocking {
            val main = database()
            val vault = database()
            val today = LocalDate.now().toString()
            val file = AndroidInboxFile.forBudget(context, "background")
            openSealedInbox(vault, main, file, "background", "secret", today)
            assertNotNull(InboxPublicKeys.read(main, "background"))
            val input = AutomationTransactionInput("-12.40", account = "Holiday card")
            sealAutomatedTransaction(main, file, "background", input, "Tasker", today, 1L)

            applyBackgroundSealedInbox(context, main, vault, "background", "secret")

            assertEquals(1, file.lines().size)
            main.close()
            vault.close()
        }

    @Test
    fun aPaymentThatCouldNotBeSavedIsPostedWithANeutralLockScreenVersion() {
        shadowOf(context as Application).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)

        postCaptureFailed(context, "Spent 12.40 at Corner", "No account. Spent 12.40 at Corner")
        postCaptureFailed(context, "Spent 3.00 at Bakery", "No account. Spent 3.00 at Bakery")

        val posted = shadowOf(context.getSystemService(NotificationManager::class.java)).allNotifications
        assertEquals(2, posted.size)
        posted.forEach {
            val public = checkNotNull(it.publicVersion)
            assertEquals(context.getString(R.string.notification_hidden_details), public.extras.getString(Notification.EXTRA_TEXT))
        }
    }

    private fun database(): TandemDatabase =
        Room
            .inMemoryDatabaseBuilder<TandemDatabase>(context)
            .setDriver(AndroidSQLiteDriver())
            .setQueryCoroutineContext(Dispatchers.IO)
            .build()
}
