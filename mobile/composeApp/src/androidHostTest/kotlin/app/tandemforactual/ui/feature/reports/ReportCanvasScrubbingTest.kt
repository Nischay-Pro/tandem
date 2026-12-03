package app.tandemforactual.ui.feature.reports

import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.core.state.ReportKind
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ReportCanvasScrubbingTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val data =
        ReportDataBundle(
            categories = emptyList(),
            monthly = emptyList(),
            incomeAndSpending = emptyList(),
            budgetedSpent = emptyList(),
            netWorth =
                listOf(
                    NetWorthPoint("2025-01", "Jan 2025", 100_000, 0),
                    NetWorthPoint("2025-02", "Feb 2025", 150_000, 0),
                    NetWorthPoint("2025-03", "Mar 2025", 120_000, 0),
                ),
            displaySettings = null,
        )

    @Test
    fun draggingAlongTheChartMovesTheSelectionAndKeepsItAfterLifting() {
        var selected: Int? = null
        setChart(holdToScrub = false) { selected = it }

        chart().performTouchInput { swipe(Offset(width * 0.1f, centerY), Offset(width * 0.9f, centerY), 300) }
        composeTestRule.waitForIdle()

        assertEquals(2, selected)
    }

    @Test
    fun aScrollingChartLeavesASwipeToTheScrollAndScrubsAfterAHold() {
        var selected: Int? = null
        setChart(holdToScrub = true) { selected = it }

        chart().performTouchInput { swipe(Offset(width * 0.1f, centerY), Offset(width * 0.9f, centerY), 100) }
        composeTestRule.waitForIdle()
        assertNull(selected)

        chart().performTouchInput {
            down(Offset(width * 0.1f, centerY))
            advanceEventTime(viewConfiguration.longPressTimeoutMillis + 100)
            moveTo(Offset(width * 0.5f, centerY))
            up()
        }
        composeTestRule.waitForIdle()
        assertEquals(1, selected)
    }

    @Test
    fun aVerticalScrollThatStartsOnTheChartPutsTheSelectionBack() {
        var selected: Int? = null
        setChart(holdToScrub = false) { selected = it }
        chart().performTouchInput { swipe(Offset(width * 0.1f, centerY), Offset(width * 0.9f, centerY), 300) }
        composeTestRule.waitForIdle()

        chart().performTouchInput { swipe(Offset(width * 0.1f, height * 0.05f), Offset(width * 0.1f, bottom), 200) }
        composeTestRule.waitForIdle()

        assertEquals(2, selected)
    }

    private fun setChart(
        holdToScrub: Boolean,
        onSelection: (Int?) -> Unit,
    ) {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                ReportCanvas(
                    kind = ReportKind.NET_WORTH,
                    data = data,
                    modifier = Modifier.size(300.dp, 180.dp),
                    onNetWorthSelectionChange = onSelection,
                    holdToScrub = holdToScrub,
                )
            }
        }
    }

    private fun chart() = composeTestRule.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.ProgressBarRangeInfo))
}
