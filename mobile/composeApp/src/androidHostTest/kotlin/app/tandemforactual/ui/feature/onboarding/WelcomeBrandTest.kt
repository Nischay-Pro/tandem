package app.tandemforactual.ui.feature.onboarding

import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.width
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemMotion
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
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
        composeTestRule.mainClock.advanceTimeBy(TandemMotion.BREATH_MILLIS.toLong())
        assertTrue(markWidth() < RESTING_WIDTH - 1.dp, "the mark should breathe while the screen opens, was ${markWidth()}")

        composeTestRule.mainClock.advanceTimeBy(2L * TandemMotion.RESTING_BREATHS * TandemMotion.BREATH_MILLIS + SETTLE_MILLIS)
        repeat(SAMPLES) {
            assertEquals(RESTING_WIDTH.value, markWidth().value, 0.5f)
            composeTestRule.mainClock.advanceTimeBy(TandemMotion.BREATH_MILLIS.toLong() / 2)
        }
    }

    @Test
    fun theWelcomeMarkStaysStillWithReducedMotion() {
        composeTestRule.mainClock.autoAdvance = false
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) { WelcomeBrand() }
        }
        repeat(SAMPLES) {
            composeTestRule.mainClock.advanceTimeBy(TandemMotion.BREATH_MILLIS.toLong() / 2)
            assertEquals(RESTING_WIDTH.value, markWidth().value, 0.5f)
        }
    }

    private fun markWidth(): Dp = composeTestRule.onNodeWithContentDescription("Tandem").getBoundsInRoot().width

    private companion object {
        const val SETTLE_MILLIS = 2_000L
        const val SAMPLES = 5
        val RESTING_WIDTH = 96.dp
    }
}
