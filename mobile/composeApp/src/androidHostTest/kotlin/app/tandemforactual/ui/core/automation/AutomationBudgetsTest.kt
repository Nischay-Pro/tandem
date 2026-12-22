package app.tandemforactual.ui.core.automation

import app.tandemforactual.api.client.BudgetCatalogItem
import app.tandemforactual.data.store.AppPreferencesStore
import app.tandemforactual.data.store.serverIdentity
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.automation_error_other_server
import app.tandemforactual.ui.generated.resources.automation_error_unknown_budget
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlinx.serialization.json.JsonPrimitive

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

    @Test
    fun aBudgetKeptUnderAnotherSignInIsNeitherOfferedNorRead() {
        val mine = serverIdentity("https://a.example", "actual:a.example#ana")
        val theirs = JsonPrimitive(serverIdentity("https://a.example", "actual:a.example#ben"))
        val signedIn = stored + (AppPreferencesStore.ACTIVE_SERVER_KEY to mine)
        val otherOpen = signedIn + (AppPreferencesStore.BUDGET_SERVERS_KEY to """{"home":$theirs}""")
        val otherListed = signedIn + (AppPreferencesStore.BUDGET_SERVERS_KEY to """{"work":$theirs}""")

        assertEquals(listOf("work"), AutomationBudgets.decode(otherOpen).map { it.id })
        for (kind in AutomationKind.entries) {
            val refused = assertFailsWith<AutomationException> { automationTarget(otherOpen, kind) }
            assertEquals(uiText(Res.string.automation_error_other_server), refused.text)
            assertEquals(
                AutomationErrorCode.NO_BUDGET,
                assertFailsWith<AutomationException> { automationTarget(otherListed, kind, "work") }.code,
            )
        }
        assertEquals(null, automationNamesTarget(otherOpen))
        assertEquals(null, automationNamesTarget(otherOpen, budgetId = "home"))
    }
}
