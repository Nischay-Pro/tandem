package app.tandemforactual.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class EncryptedWidgetTest {
    private val context = RuntimeEnvironment.getApplication()
    private val encrypted = mapOf("selectedBudgetId" to "b1", "selectedBudgetEncrypted" to "true")
    private val kept = { id: String -> if (id == "b1") "secret" else null }

    @Test
    fun widgetsStayLockedWhileWidgetAmountsAreOffEvenWithAKeptPassword() {
        assertNull(TandemWidgets.widgetVaultKey(encrypted, kept))
        assertNull(TandemWidgets.widgetVaultKey(encrypted + ("encryptedWidgetAmounts" to "false"), kept))
    }

    @Test
    fun widgetsOpenTheBudgetOnlyWithWidgetAmountsOnAndAKeptPassword() {
        val optedIn = encrypted + ("encryptedWidgetAmounts" to "true")
        assertEquals("b1" to "secret", TandemWidgets.widgetVaultKey(optedIn, kept))
        assertNull(TandemWidgets.widgetVaultKey(optedIn) { null })
        assertNull(TandemWidgets.widgetVaultKey(optedIn - "selectedBudgetEncrypted", kept))
        assertNull(TandemWidgets.widgetVaultKey(optedIn - "selectedBudgetId", kept))
    }

    @Test
    fun noPasswordIsKeptForWidgetsByDefault() {
        assertNull(backgroundBudgetPassword(context, "b1"))
    }
}
