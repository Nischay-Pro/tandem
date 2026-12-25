package app.tandemforactual.ui.feature.budget.components

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveCategorySummary
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import kotlin.test.Test
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
class GoalTemplateRestoreTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val session = TandemMobileSession(TandemApiClient(), null, { 0L })

    private val groceries = LiveCategorySummary("groceries", "Groceries", 0, 0, 0)

    @Test
    fun aTemplateTypedBeforeTheProcessEndedComesBackWhenTheSheetOpensAgain() {
        val state = AppState().apply { selectedBudgetId = "household-budget" }
        var visible by mutableStateOf(false)
        val restoration = StateRestorationTester(composeTestRule)
        restoration.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                GoalTemplateEditorSheet(visible, state, session, groceries, "", rememberCoroutineScope()) {}
            }
        }
        composeTestRule.runOnIdle { visible = true }
        composeTestRule.onNodeWithText("Save by a date").performClick()

        composeTestRule.runOnIdle { visible = false }
        restoration.emulateSavedInstanceStateRestore()
        composeTestRule.runOnIdle { visible = true }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("Cancel").performClick()
        composeTestRule.onNodeWithText("Discard changes?").assertExists()
    }
}
