package app.tandemforactual.ui.feature.onboarding

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemMotion
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import kotlin.test.Test
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class WelcomeBrandTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun theWelcomeMarkBreathesAFewTimesThenRests() {
        composeTestRule.mainClock.autoAdvance = false
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = false) { WelcomeBrand() }
        }
        composeTestRule.mainClock.advanceTimeBy(2L * TandemMotion.RESTING_BREATHS * TandemMotion.BREATH_MILLIS + SETTLE_MILLIS)
        composeTestRule.mainClock.autoAdvance = true
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Tandem").assertExists()
    }

    @Test
    fun theWelcomeMarkStaysStillWithReducedMotion() {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) { WelcomeBrand() }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Tandem").assertExists()
    }

    private companion object {
        const val SETTLE_MILLIS = 2_000L
    }
}
