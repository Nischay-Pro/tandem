package app.tandemforactual.android

import android.content.Intent
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class WidgetRebootTest {
    private val context = RuntimeEnvironment.getApplication()

    @Test
    fun oneWidgetReceiverRedrawsEverythingAfterARebootOrUpdate() {
        listOf(Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED).forEach { action ->
            val receivers = context.packageManager.queryBroadcastReceivers(Intent(action).setPackage(context.packageName), 0)

            assertEquals(
                action,
                listOf(BudgetWidget::class.java.name),
                receivers.map { it.activityInfo.name }.filter { it.startsWith("app.tandemforactual.android") },
            )
        }
    }
}
