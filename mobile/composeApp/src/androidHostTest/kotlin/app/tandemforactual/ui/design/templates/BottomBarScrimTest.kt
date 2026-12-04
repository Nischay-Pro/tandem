package app.tandemforactual.ui.design.templates

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.design.theme.tandemPalette
import kotlin.math.abs
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w400dp-h800dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class BottomBarScrimTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private var theme by mutableStateOf(ThemeMode.LIGHT)
    private var pageTaps = 0
    private var barTaps = 0
    private lateinit var colors: Colors

    private class Colors(
        val page: Color,
        val bar: Color,
        val background: Color,
    )

    private fun show() {
        composeTestRule.setContent {
            TandemTheme(theme, AccentChoice.ACTUAL_PURPLE, reduceMotion = true, animateThemeChanges = false) {
                val palette = tandemPalette
                colors = Colors(palette.accent, palette.raised, palette.background)
                Box(Modifier.size(width = 360.dp, height = 720.dp).testTag(HOST)) {
                    Box(
                        Modifier
                            .fillMaxSize()
                            .testTag("page")
                            .background(palette.accent)
                            .clickable { pageTaps++ },
                    )
                    ScrimmedBottomBar(
                        insets = WindowInsets(bottom = 24.dp),
                        modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().testTag("bar-area"),
                    ) {
                        Box(
                            Modifier
                                .size(width = 200.dp, height = 56.dp)
                                .testTag("bar")
                                .background(palette.raised)
                                .clickable { barTaps++ },
                        )
                    }
                }
            }
        }
        composeTestRule.waitForIdle()
    }

    @Test
    fun theScrimSpansFromTheBarToTheWindowBottom() {
        show()
        val host = composeTestRule.onNodeWithTag(HOST).fetchSemanticsNode().boundsInRoot
        val scrim = composeTestRule.onNodeWithTag(BOTTOM_BAR_SCRIM_TAG, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        val bar = composeTestRule.onNodeWithTag("bar").fetchSemanticsNode().boundsInRoot

        assertTrue(abs(scrim.bottom - host.bottom) < 1f, "the scrim should reach the window bottom")
        assertTrue(scrim.top <= bar.top, "the scrim should start at or above the bar")
        assertEquals(host.width, scrim.width, "the scrim should span the window's width")
    }

    @Test
    fun theScrimDrawsBehindTheBarInEveryTheme() {
        show()
        listOf(ThemeMode.LIGHT, ThemeMode.DARK, ThemeMode.PURE_BLACK).forEach { mode ->
            theme = mode
            composeTestRule.waitForIdle()
            val image = composeTestRule.onNodeWithTag(HOST).captureToImage().toPixelMap()
            val host = composeTestRule.onNodeWithTag(HOST).fetchSemanticsNode().boundsInRoot
            val bar =
                composeTestRule
                    .onNodeWithTag("bar")
                    .fetchSemanticsNode()
                    .boundsInRoot
                    .translate(-host.left, -host.top)
            val gestureArea = (bar.bottom + image.height) / 2

            assertClose(colors.background, image[2, gestureArea.toInt()], "$mode: page hidden behind the gesture area")
            assertClose(colors.background, image[2, bar.bottom.toInt() + 4], "$mode: page hidden under the bar")
            assertClose(colors.bar, image[bar.center.x.toInt(), bar.center.y.toInt()], "$mode: the bar sits on top")
            assertClose(colors.page, image[2, image.height / 2], "$mode: the page shows above the fade")
        }
    }

    @Test
    fun touchesBesideTheBarReachThePage() {
        show()
        val bar = composeTestRule.onNodeWithTag("bar").fetchSemanticsNode().boundsInRoot
        val area = composeTestRule.onNodeWithTag("bar-area").fetchSemanticsNode().boundsInRoot

        composeTestRule.onRoot().performTouchInput { click(Offset(4f, bar.center.y)) }
        composeTestRule.onRoot().performTouchInput { click(Offset(4f, area.bottom - 4f)) }
        composeTestRule.onRoot().performTouchInput { click(bar.center) }
        composeTestRule.waitForIdle()

        assertEquals(2, pageTaps)
        assertEquals(1, barTaps)
    }

    private fun assertClose(
        expected: Color,
        actual: Color,
        message: String,
    ) {
        val close =
            abs(expected.red - actual.red) < 0.02f &&
                abs(expected.green - actual.green) < 0.02f &&
                abs(expected.blue - actual.blue) < 0.02f
        assertTrue(close, "$message: expected $expected, was $actual")
    }

    private companion object {
        const val HOST = "scrimHost"
    }
}
