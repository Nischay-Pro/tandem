package app.tandemforactual.ui.feature.rules

import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
class RuleEditorRestoreTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val session = TandemMobileSession(TandemApiClient(), null, { 0L })

    private fun rule(notes: String) =
        BudgetRecordEntity(
            budgetId = "household-budget",
            recordType = "rules",
            recordId = "rule-rent",
            remoteJson =
                """{"stage":null,"conditionsOp":"and","conditions":[{"field":"notes","op":"contains","value":"$notes"}],""" +
                    """"actions":[{"op":"set","field":"category","value":"category-1"}]}""",
            remoteRevision = "r",
            localJson = null,
            localDeleted = false,
            remoteDeleted = false,
            syncGeneration = "g",
            recordDate = null,
            accountId = null,
            categoryId = null,
            payeeId = null,
            amountMinor = null,
            budgetMonth = null,
            displayName = "Rent",
        )

    private fun openState() =
        AppState().apply {
            selectedBudgetId = "household-budget"
            ruleEditorRuleId = "rule-rent"
        }

    private fun load(notes: String) {
        session.ruleRecords = listOf(rule(notes))
        session.recordsBudgetId = "household-budget"
    }

    private fun unload() {
        session.ruleRecords = emptyList()
        session.recordsBudgetId = ""
    }

    private fun showAfterProcessEnds(afterRestore: () -> Unit) {
        var state = openState()
        val restoration = StateRestorationTester(composeTestRule)
        // The pane: a dialog keeps its saved state in the activity, which this tester doesn't restore.
        restoration.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) { RuleEditorPane(state, session) {} }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Last").performClick()
        composeTestRule.runOnIdle {
            unload()
            state = openState()
        }
        restoration.emulateSavedInstanceStateRestore()
        composeTestRule.waitForIdle()
        afterRestore()
    }

    @Test
    fun anEditOfAnExistingRuleSurvivesWhenItsRecordArrivesAfterTheFirstFrame() {
        load("rent")
        showAfterProcessEnds {
            composeTestRule.runOnIdle { load("rent") }
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithContentDescription("Close").performClick()
            composeTestRule.onNodeWithText("Discard changes?").assertExists()
        }
    }

    @Test
    fun aRuleThatChangedOnAnotherDeviceDropsTheRestoredEditAndSaysSo() {
        load("rent")
        showAfterProcessEnds {
            composeTestRule.runOnIdle { load("mortgage") }
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithText("This rule changed on another device, so what you typed was not kept.").assertExists()
            composeTestRule.onNodeWithContentDescription("Close").performClick()
            composeTestRule.onNodeWithText("Discard changes?").assertDoesNotExist()
        }
    }

    @Test
    fun aRestoredRuleThatWasDeletedMeanwhileClosesTheEditor() {
        val state = openState()
        session.recordsBudgetId = "household-budget"
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) { RuleEditorSheet(state, session) {} }
        }
        composeTestRule.waitForIdle()

        assertNull(state.ruleEditorRuleId)
    }

    @Test
    fun theEditorStaysWhileTheBudgetsRulesAreStillBeingRead() {
        val state = openState()
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) { RuleEditorSheet(state, session) {} }
        }
        composeTestRule.waitForIdle()

        assertEquals("rule-rent", state.ruleEditorRuleId)
    }
}
