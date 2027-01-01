package app.tandemforactual.ui.feature.reports

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.tandemforactual.data.actual.ActualRelease
import app.tandemforactual.data.planning.CustomReport
import app.tandemforactual.data.planning.ReportInterval
import app.tandemforactual.data.planning.ReportOptions
import app.tandemforactual.data.planning.ReportRange
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class IncludeCurrentMonthToggleTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private fun show(
        report: CustomReport,
        release: ActualRelease = ActualRelease.ACTUAL_26_12,
    ): () -> CustomReport {
        var latest = report
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                var draft by remember { mutableStateOf(report) }
                IncludeCurrentMonthToggle(draft, release) {
                    draft = it
                    latest = it
                }
            }
        }
        return { latest }
    }

    @Test
    fun lastMonthShowsTheSavedValueGreyedOut() {
        val latest = show(CustomReport("r", "R", ReportRange.LAST_MONTH, options = ReportOptions(includeCurrentInterval = false)))
        val switch = composeTestRule.onNode(isToggleable())
        switch.assertIsNotEnabled().assertIsOff()
        switch.performClick()
        switch.assertIsOff()
        assertEquals(false, latest().options.includeCurrentInterval)
    }

    @Test
    fun lastMonthShowsItsSwitchOffFrom271() {
        show(CustomReport("r", "R", ReportRange.LAST_MONTH), ActualRelease.ACTUAL_27_1)
        composeTestRule.onNode(isToggleable()).assertIsNotEnabled().assertIsOff()
    }

    @Test
    fun thisMonthShowsTheSavedValueGreyedOut() {
        val latest = show(CustomReport("r", "R", ReportRange.THIS_MONTH))
        val switch = composeTestRule.onNode(isToggleable())
        switch.assertIsNotEnabled().assertIsOn()
        switch.performClick()
        switch.assertIsOn()
        assertEquals(true, latest().options.includeCurrentInterval)
    }

    @Test
    fun lastMonthsStayChangeable() {
        val latest = show(CustomReport("r", "R", ReportRange.LAST_3_MONTHS))
        val switch = composeTestRule.onNode(isToggleable())
        switch.assertIsEnabled().assertIsOn()
        switch.performClick()
        switch.assertIsOff()
        assertEquals(false, latest().options.includeCurrentInterval)
    }

    @Test
    fun lastWeekReadsAsAPeriodAndStaysChangeable() {
        val latest = show(CustomReport("r", "R", ReportRange.LAST_WEEK, interval = ReportInterval.WEEKLY))
        composeTestRule.onNodeWithText("Include this period").assertExists()
        val switch = composeTestRule.onNode(isToggleable())
        switch.assertIsEnabled().assertIsOn()
        switch.performClick()
        assertEquals(false, latest().options.includeCurrentInterval)
    }
}
