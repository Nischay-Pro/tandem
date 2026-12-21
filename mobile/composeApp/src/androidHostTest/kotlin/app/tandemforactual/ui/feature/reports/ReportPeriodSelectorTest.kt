package app.tandemforactual.ui.feature.reports

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import app.tandemforactual.ui.core.state.ReportPeriodMode
import app.tandemforactual.ui.core.state.ReportRangePreset
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ReportPeriodSelectorTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun calendarYearPillsSitAfterTheRollingRangesAndShowTheirMonths() {
        var period: Pair<ReportPeriodMode, ReportRangePreset>? = null
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                ReportPeriodSelector(
                    monthId = "2024-03",
                    mode = ReportPeriodMode.RANGE,
                    rangePreset = ReportRangePreset.LAST_YEAR,
                    availableMonthIds = emptyList(),
                    currentPeriod = "2024-03",
                    onMonthChange = {},
                    onPeriodChange = { mode, preset -> period = mode to preset },
                )
            }
        }

        composeTestRule.onNodeWithText("Year to date").performScrollTo().performClick()
        assertEquals(ReportPeriodMode.RANGE to ReportRangePreset.YEAR_TO_DATE, period)
        composeTestRule.onNodeWithText("Last year").assertExists()
        composeTestRule.onNodeWithContentDescription("Previous end month").assertDoesNotExist()
    }

    @Test
    fun netWorthPillsLeaveOutCalendarYears() {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                NetWorthRangePills(ReportRangePreset.ALL_TIME, {})
            }
        }

        composeTestRule.onNodeWithText("All").assertExists()
        composeTestRule.onNodeWithText("Year to date").assertDoesNotExist()
        composeTestRule.onNodeWithText("Last year").assertDoesNotExist()
    }
}
