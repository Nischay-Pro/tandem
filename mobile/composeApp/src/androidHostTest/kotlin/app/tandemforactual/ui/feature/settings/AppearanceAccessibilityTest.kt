package app.tandemforactual.ui.feature.settings

import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AppearanceAccessibilityTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun appearanceChoicesExposeRadioRoleAndSelection() {
        val state = AppState()
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                AppearanceScreen(state)
            }
        }

        val radioButton = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton)

        composeTestRule.onNodeWithContentDescription("Comfortable").assert(radioButton).assertIsSelected()
        composeTestRule.onNodeWithContentDescription("Compact").assert(radioButton).assertIsNotSelected()
        composeTestRule.onNodeWithContentDescription("Modern color theme", substring = true).assert(radioButton).assertIsSelected()
        composeTestRule.onNodeWithContentDescription("Clarity color theme", substring = true).assert(radioButton).assertIsNotSelected()
    }
}
