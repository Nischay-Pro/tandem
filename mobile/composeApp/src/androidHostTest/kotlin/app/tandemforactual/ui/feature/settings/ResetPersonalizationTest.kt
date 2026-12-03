package app.tandemforactual.ui.feature.settings

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ResetPersonalizationTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun resettingHomeAsksFirst() {
        val state = AppState().apply { selectedBudgetId = "budget-1" }
        state.updateExperience { it }
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                ResetPersonalizationRow(state)
            }
        }
        composeTestRule.onNodeWithText("Reset personalization").performClick()
        composeTestRule.onNodeWithText("Reset personalization?").assertExists()
        composeTestRule.onNodeWithText("Keep my Home").performClick()
        assertNotNull(state.experience)

        composeTestRule.onNodeWithText("Reset personalization").performClick()
        composeTestRule.onNodeWithText("Reset").performClick()
        assertNull(state.experience)
    }
}
