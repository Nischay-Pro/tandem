package app.tandemforactual.ui.core.automation

import app.tandemforactual.data.store.BudgetDisplaySettings
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class WholeCurrencyAutomationTest {
    private val yen = BudgetDisplaySettings("JPY", "¥", 0, "comma-dot", false, "before", false)

    @Test
    fun yenAreWholeUnitsAndDecimalsAreRefused() {
        assertEquals(-150_000L, automationAmount("-1,500", yen))
        assertEquals(-150_000L, automationPlainAmount("-1500", yen))
        val error = assertFailsWith<AutomationException> { automationAmount("-12.50", yen) }
        assertEquals(AutomationErrorCode.AMOUNT, error.code)
    }
}
