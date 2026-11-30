package app.tandemforactual.ui.feature.reports

import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNode
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.core.format.formatReportCurrency
import app.tandemforactual.ui.core.state.ReportKind
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ReportCanvasAccessibilityTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val data =
        ReportDataBundle(
            categories = emptyList(),
            monthly = emptyList(),
            incomeAndSpending =
                listOf(
                    MonthlyMoneyPoint("2025-01", "Jan 2025", 100_000, 50_000),
                    MonthlyMoneyPoint("2025-02", "Feb 2025", 120_000, 70_000),
                ),
            budgetedSpent = emptyList(),
            netWorth = emptyList(),
            displaySettings = null,
        )

    @Test
    fun screenReaderCanAdjustReportSeriesAndHearTheSelectedPoint() {
        setReportCanvas()

        val chart = chart()
        chart.performSemanticsAction(SemanticsActions.SetProgress) { action ->
            assertTrue(action?.invoke(0f) == true)
        }
        composeTestRule.waitForIdle()

        val config = chart.fetchSemanticsNode().config
        assertEquals(
            ProgressBarRangeInfo(current = 0f, range = 0f..3f, steps = 2),
            config.getOrNull(SemanticsProperties.ProgressBarRangeInfo),
        )
        assertEquals(
            "Selected: Jan 2025: income ${formatReportCurrency(100_000, null)}",
            config.getOrNull(SemanticsProperties.StateDescription),
        )
    }

    @Test
    fun keyboardArrowsMoveBetweenReportSeries() {
        setReportCanvas()

        val chart = chart()
        chart.performSemanticsAction(SemanticsActions.RequestFocus) { action ->
            assertTrue(action?.invoke() == true)
        }
        chart.performKeyInput {
            keyDown(Key.DirectionLeft)
            keyUp(Key.DirectionLeft)
        }

        assertEquals(
            "Selected: Feb 2025: income ${formatReportCurrency(120_000, null)}",
            chart.fetchSemanticsNode().config.getOrNull(SemanticsProperties.StateDescription),
        )
    }

    private fun setReportCanvas() {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                ReportCanvas(
                    kind = ReportKind.INCOME_AND_SPENDING,
                    data = data,
                    netWorthScope = "All accounts",
                    modifier = Modifier.size(320.dp, 180.dp),
                )
            }
        }
    }

    private fun chart() =
        composeTestRule.onNode(
            SemanticsMatcher.keyIsDefined(SemanticsProperties.ProgressBarRangeInfo),
        )
}
