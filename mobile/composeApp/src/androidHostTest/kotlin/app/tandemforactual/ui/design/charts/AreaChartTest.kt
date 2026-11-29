package app.tandemforactual.ui.design.charts

import androidx.compose.foundation.layout.Column
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AreaChartTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun allNegativeAndZeroHeightChartsRenderWithoutDegenerateGradientCrash() {
        val cases =
            listOf(
                listOf(-100L, -50L, -25L) to 180.dp,
                listOf(-100L, 0L, -50L) to 180.dp,
                listOf(25L, 50L, 100L) to 180.dp,
                listOf(-50L, 50L) to 180.dp,
                listOf(-50L, 50L) to 0.dp,
            )
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                Column {
                    cases.forEachIndexed { index, (values, height) ->
                        AreaChart(
                            values,
                            "Chart $index",
                            height = height,
                            accessibilityPointDescription = { point -> "Point ${point + 1}, value ${values[point]}" },
                        )
                    }
                }
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onRoot().captureToImage()
    }
}
