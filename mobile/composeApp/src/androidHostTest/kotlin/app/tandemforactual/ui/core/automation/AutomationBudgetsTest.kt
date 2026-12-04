package app.tandemforactual.ui.core.automation

import app.tandemforactual.api.client.BudgetCatalogItem
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.automation_error_unknown_budget
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class AutomationBudgetsTest {
    private val stored =
        mapOf(
            "selectedBudgetId" to "home",
            AutomationAccess.WRITES to "true",
            AutomationAccess.READS to "true",
            AutomationBudgets.PREFERENCE to
                AutomationBudgets.encode(
                    listOf(
                        BudgetCatalogItem("home", "Home", isEncrypted = false),
                        BudgetCatalogItem("work", "Side business", isEncrypted = true),
                    ),
                ),
        )

    @Test
    fun aCallCanNameAnotherKnownBudgetByIdOrName() {
        assertEquals(AutomationTarget("home", false), automationTarget(stored, AutomationKind.WRITE))
        assertEquals(AutomationTarget("work", true), automationTarget(stored, AutomationKind.WRITE, "work"))
        assertEquals(AutomationTarget("work", true), automationTarget(stored, AutomationKind.READ, " side BUSINESS "))
        assertEquals(AutomationTarget("home", false), automationTarget(stored, AutomationKind.READ, "home"))
        assertEquals(AutomationTarget("home", false), automationTarget(stored, AutomationKind.READ, "%budget"))
        val unknown = assertFailsWith<AutomationException> { automationTarget(stored, AutomationKind.WRITE, "Holiday") }
        assertEquals(AutomationErrorCode.NO_BUDGET, unknown.code)
        assertEquals(uiText(Res.string.automation_error_unknown_budget, "Holiday"), unknown.text)
    }

    @Test
    fun namesComeFromTheChosenBudgetWhenItMayBeRead() {
        assertEquals(AutomationTarget("home", false), automationNamesTarget(stored, budgetId = "home"))
        assertEquals(null, automationNamesTarget(stored, budgetId = "work"))
        assertEquals(AutomationTarget("work", true), automationNamesTarget(stored, encryptedReadable = true, budgetId = "work"))
        assertEquals(AutomationTarget("home", false), automationNamesTarget(stored, budgetId = "gone"))
    }

    @Test
    fun theStoredListSkipsBrokenEntries() {
        assertEquals(emptyList(), AutomationBudgets.decode(emptyMap()))
        assertEquals(emptyList(), AutomationBudgets.decode(mapOf(AutomationBudgets.PREFERENCE to "not json")))
        val odd = """[{"id":"a"},{"name":"no id"},3,{"id":"b","name":"B","encrypted":true}]"""
        assertEquals(
            listOf(AutomationBudget("a", "a", false), AutomationBudget("b", "B", true)),
            AutomationBudgets.decode(mapOf(AutomationBudgets.PREFERENCE to odd)),
        )
    }
}
