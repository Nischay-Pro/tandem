package app.tandemforactual.ui.feature.reports

import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.core.format.formatReportCurrency
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.ReportKind
import app.tandemforactual.ui.core.state.maskedCurrency
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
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
            assertTrue(action(0f))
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
            assertTrue(action())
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

    @Test
    fun progressReachesBothEndsAndMasksTheSelectedAmount() {
        val hidden = data.copy(hideAmounts = true)
        setReportCanvas(hidden)
        val chart = chart()
        chart.performSemanticsAction(SemanticsActions.SetProgress) { assertTrue(it(-1f)) }
        assertEquals(
            "Selected: Jan 2025: income ${hidden.money(100_000)}",
            chart.fetchSemanticsNode().config.getOrNull(SemanticsProperties.StateDescription),
        )
        chart.performSemanticsAction(SemanticsActions.SetProgress) { assertTrue(it(9f)) }
        val config = chart.fetchSemanticsNode().config
        assertEquals("Selected: Feb 2025: spending ${hidden.money(70_000)}", config.getOrNull(SemanticsProperties.StateDescription))
        assertFalse(
            config.getOrNull(SemanticsProperties.ContentDescription).orEmpty().any { it.contains(formatReportCurrency(70_000, null)) },
        )
    }

    @Test
    fun singlePointCanOpenTransactionsWithoutTouchingTheCanvas() {
        val opened = mutableListOf<ReportWindow>()
        val single = data.copy(monthly = data.incomeAndSpending.take(1))
        val window = ReportWindow("2025-01-01", "2025-01-31", "2025-01", "2025-01", listOf("2025-01"))
        setReportCanvas(single, ReportKind.SPENDING_OVER_TIME, ReportDrillDownTarget(window) { _, _, range -> opened += range })
        val chart = composeTestRule.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.StateDescription))
        chart.assertHasClickAction().performSemanticsAction(SemanticsActions.OnClick)
        composeTestRule.onNodeWithText("View transactions").performClick()
        assertEquals(listOf(window), opened)
    }

    @Test
    fun emptyReportDoesNotOfferPointSelection() {
        setReportCanvas(data.copy(incomeAndSpending = emptyList()))
        chart().assertDoesNotExist()
        composeTestRule.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.StateDescription)).assertDoesNotExist()
    }

    @Test
    fun stackedBarReportsExposeEveryIntervalsMaskedSeriesValues() {
        val state = AppState().apply { privacyModeEnabled = true }
        val series = listOf(ReportSeries("Food", Color.Red, 300L, 300L, listOf(100L, 200L)))
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                ReportStackedBarGraph(state, series, listOf("January", "February"), labels = false)
            }
        }
        val chart = composeTestRule.onNodeWithContentDescription("Chart")
        chart.performSemanticsAction(SemanticsActions.SetProgress) { assertTrue(it(0f)) }
        assertEquals(
            "January, Food ${state.maskedCurrency(100L)}",
            chart.fetchSemanticsNode().config.getOrNull(SemanticsProperties.StateDescription),
        )
        chart.performSemanticsAction(SemanticsActions.RequestFocus) { assertTrue(it()) }
        chart.performKeyInput {
            keyDown(Key.DirectionRight)
            keyUp(Key.DirectionRight)
        }
        assertEquals(
            "February, Food ${state.maskedCurrency(200L)}",
            chart.fetchSemanticsNode().config.getOrNull(SemanticsProperties.StateDescription),
        )
    }

    @Test
    fun customBarReportsExposeTheAmountEvenWithVisibleLabelsDisabled() {
        val state = AppState()
        val series = listOf(ReportSeries("Food", Color.Red, 100L, 100L, listOf(100L)))
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                ReportBarGraph(state, series, labels = false)
            }
        }
        val bar = composeTestRule.onNodeWithText("Food")
        assertEquals(state.maskedCurrency(100L), bar.fetchSemanticsNode().config.getOrNull(SemanticsProperties.StateDescription))
    }

    private fun setReportCanvas(
        reportData: ReportDataBundle = data,
        kind: ReportKind = ReportKind.INCOME_AND_SPENDING,
        drillDown: ReportDrillDownTarget? = null,
    ) {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                ReportCanvas(
                    kind = kind,
                    data = reportData,
                    drillDown = drillDown,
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
