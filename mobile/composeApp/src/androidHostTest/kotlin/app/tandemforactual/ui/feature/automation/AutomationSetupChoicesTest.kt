package app.tandemforactual.ui.feature.automation

import kotlin.test.Test
import kotlin.test.assertEquals

class AutomationSetupChoicesTest {
    @Test
    fun typingReordersChoicesWithoutDroppingAny() {
        val choices = listOf("Groceries", "Dining out", "Coffee", "%category")
        assertEquals(choices, choicesFor(choices, ""))
        assertEquals(listOf("Coffee", "Groceries", "Dining out", "%category"), choicesFor(choices, "cof"))
        assertEquals(choices, choicesFor(choices, "zzz"))
        assertEquals(12, choicesFor((1..20).map { "Payee $it" }, "").size)
    }
}
