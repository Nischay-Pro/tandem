package app.tandemforactual.android

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class EncryptedWidgetTest {
    private val context = RuntimeEnvironment.getApplication()

    @Test
    fun widgetsOpenNoEncryptedCopyWithoutTheSavedBackgroundPassword() =
        runBlocking {
            assertNull(TandemWidgets.readableVault(context, mapOf("selectedBudgetId" to "b1")))
            assertNull(
                TandemWidgets.readableVault(context, mapOf("selectedBudgetId" to "b1", "selectedBudgetEncrypted" to "true")),
            )
            assertNull(backgroundBudgetPassword(context, "b1"))
        }
}
