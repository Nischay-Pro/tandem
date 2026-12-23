package app.tandemforactual.ui.feature.rules

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.tandemforactual.api.client.TandemApiClient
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
class RuleEditorDiscardTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val session = TandemMobileSession(TandemApiClient(), null, { 0L })

    private val state =
        AppState().apply {
            selectedBudgetId = "budget"
            ruleEditorRuleId = ""
        }

    private fun show(editor: @Composable () -> Unit) {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) { editor() }
        }
    }

    private fun closeAfterChangingTheRunOrder() {
        composeTestRule.onNodeWithText("Last").performClick()
        composeTestRule.onNodeWithContentDescription("Close").performClick()
        composeTestRule.onNodeWithText("Discard changes?").assertExists()
        assertEquals("", state.ruleEditorRuleId)
        composeTestRule.onNodeWithText("Discard").performClick()
        assertNull(state.ruleEditorRuleId)
    }

    @Test
    fun closingAFilledInNewRuleAsksFirst() {
        show { RuleEditorSheet(state, session) {} }
        closeAfterChangingTheRunOrder()
    }

    @Test
    fun closingTheEditorPaneAsksToo() {
        show { RuleEditorPane(state, session) {} }
        closeAfterChangingTheRunOrder()
    }

    @Test
    fun closingAnUntouchedNewRuleDoesNotAsk() {
        show { RuleEditorSheet(state, session) {} }
        composeTestRule.onNodeWithContentDescription("Close").performClick()
        assertNull(state.ruleEditorRuleId)
    }

    @Test
    fun aRuleBeingEditedMovesFromTheSheetToThePaneButADiscardedOneIsGone() {
        var beside by mutableStateOf(false)
        show { if (beside) RuleEditorPane(state, session) {} else RuleEditorSheet(state, session) {} }
        composeTestRule.onNodeWithText("Last").performClick()

        beside = true
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithContentDescription("Close").performClick()
        composeTestRule.onNodeWithText("Discard changes?").assertExists()
        composeTestRule.onNodeWithText("Discard").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.runOnIdle { state.ruleEditorRuleId = "" }
        composeTestRule.onNodeWithContentDescription("Close").performClick()
        assertNull(state.ruleEditorRuleId)
    }
}
