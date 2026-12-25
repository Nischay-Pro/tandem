package app.tandemforactual.ui.feature.reports

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import app.tandemforactual.data.planning.CustomReport
import app.tandemforactual.data.planning.CustomReportResult
import app.tandemforactual.data.planning.ReportGroupRow
import app.tandemforactual.data.planning.ReportGrouping
import app.tandemforactual.data.planning.ReportGroups
import app.tandemforactual.data.planning.ReportRow
import app.tandemforactual.data.planning.ReportSpecialRow
import app.tandemforactual.ui.core.search.ActivitySearchField
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.RecordNameFallbacks
import app.tandemforactual.ui.core.state.RecordNames
import app.tandemforactual.ui.core.state.maskedCurrency
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CustomReportDonutAccessibilityTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val state = AppState()
    private val opened = mutableListOf<AppRoute>()
    private val names =
        ReportNames(
            RecordNames(
                mapOf("rent" to "Rent", "food" to "Food", "zero" to "Zero"),
                emptyMap(),
                emptyMap(),
                RecordNameFallbacks("Uncategorized", "Deleted category", "No payee", "Deleted payee", "No account", "Deleted account"),
            ),
            mapOf("bills" to "Bills"),
            mapOf(ReportSpecialRow.TRANSFERS to "Transfers"),
        )
    private val rows =
        listOf(
            ReportRow("rent", -60_000, 1),
            ReportRow("food", -30_000, 1),
            ReportRow(null, -10_000, 1, special = ReportSpecialRow.TRANSFERS),
            ReportRow("zero", 0, 0),
        )
    private val result =
        CustomReportResult(
            "2025-01-01",
            "2025-01-31",
            rows,
            -100_000,
            3,
            emptyList(),
            emptyList(),
            emptyMap(),
            ReportGroups(emptyList(), listOf(ReportGroupRow(ReportRow("bills", -100_000, 3), rows))),
        )

    private fun show(
        result: CustomReportResult = this.result,
        report: CustomReport = CustomReport("r", "Report", grouping = ReportGrouping.CATEGORY_GROUP),
    ) {
        val navigation =
            AppNavigation(
                open = { opened += it },
                reset = {},
                replaceTop = {},
                newTransaction = {},
                selectTab = {},
                back = {},
                backToList = {},
            )
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                ReportDonutGraph(
                    state,
                    navigation,
                    report,
                    result,
                    names,
                    true,
                )
            }
        }
    }

    private fun chart() = composeTestRule.onNodeWithContentDescription("Donut")

    private fun select(position: Float) {
        chart().performSemanticsAction(SemanticsActions.SetProgress) { assertTrue(it(position)) }
    }

    private fun selectedDescription() = chart().fetchSemanticsNode().config.getOrNull(SemanticsProperties.StateDescription)

    @Test
    fun theChartTakesKeyboardFocusAndArrowKeysChooseSlices() {
        show()
        val first = selectedDescription()

        chart().performSemanticsAction(SemanticsActions.RequestFocus)
        chart().assertIsFocused()
        chart().performKeyInput { pressKey(Key.DirectionLeft) }
        composeTestRule.waitForIdle()

        assertNotEquals(first, selectedDescription())
        chart().assertIsFocused()
    }

    @Test
    fun everyVisibleSliceCanBeSelectedAndTheGroupAndCategoryCanOpenDetails() {
        show()
        assertEquals("Category, Rent, ${state.maskedCurrency(60_000)}", selectedDescription())
        select(0f)
        assertEquals("Group, Bills, ${state.maskedCurrency(100_000)}", selectedDescription())
        chart().assertHasClickAction().performSemanticsAction(SemanticsActions.OnClick)
        select(1f)
        select(2f)
        assertEquals("Category, Food, ${state.maskedCurrency(30_000)}", selectedDescription())
        chart().performSemanticsAction(SemanticsActions.RequestFocus) { assertTrue(it()) }
        chart().performKeyInput {
            keyDown(Key.Enter)
            keyUp(Key.Enter)
        }
        assertEquals(listOf(AppRoute.ACTIVITY_SEARCH, AppRoute.ACTIVITY_SEARCH), opened)
        select(3f)
        assertEquals("Category, Transfers, ${state.maskedCurrency(10_000)}", selectedDescription())
        chart().assertHasClickAction()
        select(4f)
        assertEquals("Category, Transfers, ${state.maskedCurrency(10_000)}", selectedDescription())
    }

    @Test
    fun hiddenAmountsStayMaskedWhileKeyboardMovesBetweenRings() {
        state.privacyModeEnabled = true
        show()
        chart().performSemanticsAction(SemanticsActions.RequestFocus) { assertTrue(it()) }
        chart().performKeyInput {
            keyDown(Key.DirectionLeft)
            keyUp(Key.DirectionLeft)
        }
        assertEquals("Group, Bills, ${state.maskedCurrency(100_000)}", selectedDescription())
        chart().performKeyInput {
            keyDown(Key.DirectionRight)
            keyUp(Key.DirectionRight)
        }
        assertEquals("Category, Rent, ${state.maskedCurrency(60_000)}", selectedDescription())
    }

    @Test
    fun tappingASliceStillSelectsAndThenOpensItsTransactions() {
        show()
        val chart = chart()
        chart.performTouchInput { click(Offset(centerX - width * 0.38f, centerY)) }
        assertEquals("Category, Food, ${state.maskedCurrency(30_000)}", selectedDescription())
        chart.performTouchInput { click(Offset(centerX - width * 0.38f, centerY)) }
        assertEquals(listOf(AppRoute.ACTIVITY_SEARCH), opened)
    }

    @Test
    fun anIntervalSliceOpensItsOwnDays() {
        val intervals = listOf(ReportRow("2025-01", -60_000, 1), ReportRow("2025-02", -40_000, 1))
        show(
            result.copy(rows = intervals, groups = null, intervalDays = mapOf("2025-01" to ("2025-01-01" to "2025-01-15"))),
            CustomReport("r", "Report", grouping = ReportGrouping.INTERVAL),
        )
        chart().assertHasClickAction().performSemanticsAction(SemanticsActions.OnClick)
        assertEquals(listOf(AppRoute.ACTIVITY_SEARCH), opened)
        assertEquals("2025-01-01..2025-01-15", state.activitySearchFilters.single { it.field == ActivitySearchField.DATE_RANGE }.value)
    }

    @Test
    fun emptyDonutExposesNoSelectableSlice() {
        show(result.copy(rows = emptyList(), groups = null, totalMinor = 0))
        chart().assertHasNoClickAction()
        assertNull(selectedDescription())
        assertNull(chart().fetchSemanticsNode().config.getOrNull(SemanticsProperties.ProgressBarRangeInfo))
    }
}
