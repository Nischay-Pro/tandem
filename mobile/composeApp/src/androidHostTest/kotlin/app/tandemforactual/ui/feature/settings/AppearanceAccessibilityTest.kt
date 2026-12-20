package app.tandemforactual.ui.feature.settings

import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.design.theme.wcagContrastRatio
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AppearanceAccessibilityTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun highContrastSwitchUpdatesTheSharedTheme() {
        val state = AppState()
        var textContrast = 0f
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, highContrast = state.highContrast) {
                textContrast = wcagContrastRatio(tandemPalette.accent, tandemPalette.accentSurface)
                AppearanceScreen(state)
            }
        }
        val toggle = composeTestRule.onNodeWithText("High contrast")
        toggle
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Switch))
            .assertIsOff()
            .performClick()
            .assertIsOn()
        composeTestRule.runOnIdle {
            assertTrue(state.highContrast)
            assertTrue(textContrast >= 7f)
        }
        toggle.performClick().assertIsOff()
        composeTestRule.runOnIdle { assertFalse(state.highContrast) }
    }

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
        composeTestRule.onNodeWithContentDescription("Compact").performSemanticsAction(SemanticsActions.OnClick).assertIsSelected()
        composeTestRule.onNodeWithContentDescription("Comfortable").assertIsNotSelected()
        composeTestRule
            .onNodeWithContentDescription(
                "Clarity color theme",
                substring = true,
            ).performSemanticsAction(SemanticsActions.OnClick)
            .assertIsSelected()
        composeTestRule.onNodeWithContentDescription("Modern color theme", substring = true).assertIsNotSelected()
    }
}
