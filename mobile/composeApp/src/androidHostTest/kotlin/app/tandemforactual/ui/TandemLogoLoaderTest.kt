package app.tandemforactual.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemLogoLoader
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.design.theme.exchangeOffset
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class TandemLogoLoaderTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun barsRestOnTheMarkThenTradePlaces() {
        assertNear(Offset.Zero, exchangeOffset(0f))
        assertNear(Offset.Zero, exchangeOffset(0.08f))
        assertNear(Offset(180f, 104.57378f), exchangeOffset(0.5f))
        assertNear(Offset.Zero, exchangeOffset(0.95f))
    }

    @Test
    fun returnLegMirrorsTheOutwardLeg() {
        val outward = exchangeOffset(0.27f)
        val back = exchangeOffset(0.73f)
        assertNear(Offset(180f, 104.57378f), outward + back)
    }

    @Test
    fun loaderKeepsItsDescriptionWhenMotionIsReduced() {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                TandemLogoLoader(contentDescription = "Opening budget")
            }
        }
        composeTestRule.onNodeWithContentDescription("Opening budget").assertExists()
    }

    private fun assertNear(
        expected: Offset,
        actual: Offset,
    ) {
        assertEquals(expected.x, actual.x, 0.5f)
        assertEquals(expected.y, actual.y, 0.5f)
    }
}
