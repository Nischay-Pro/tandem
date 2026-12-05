package app.tandemforactual.ui.design.charts

import androidx.compose.foundation.layout.Column
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class BandChartTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun bandsAcrossZeroAndEmptyChartsRenderAndScrubbingReportsThePoint() {
        var scrubbed: Int? = null
        val line = listOf(100L, 40L, -20L)
        val outer = ChartBand(listOf(80L, -10L, -90L), listOf(120L, 90L, 50L), outlined = true)
        val inner = ChartBand(listOf(90L, 20L, -50L), listOf(110L, 60L, 10L))
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                Column {
                    BandChart(
                        line,
                        listOf(outer, inner),
                        "Fan",
                        selected = 1,
                        accessibilityPointDescription = { "Point $it" },
                        edgeLabels = "Now" to "Later",
                        onScrub = { scrubbed = it },
                    )
                    BandChart(emptyList(), emptyList(), "Empty", height = 0.dp, accessibilityPointDescription = { "" })
                    BandChartLegend("Median", listOf("10th to 90th", "25th to 75th"))
                }
            }
        }
        composeTestRule.onNodeWithContentDescription("Fan").performSemanticsAction(SemanticsActions.SetProgress) { it(2f) }
        composeTestRule.waitForIdle()
        assertEquals(2, scrubbed)
        composeTestRule.onNodeWithText("25th to 75th").assertExists()
        composeTestRule.onRoot().captureToImage()
    }
}
