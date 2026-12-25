package app.tandemforactual.ui.feature.schedules

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import app.tandemforactual.data.actual.ShortMonths
import app.tandemforactual.ui.core.format.platformTodayIsoDate
import app.tandemforactual.ui.core.state.formatLiveDate
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.feature.schedules.components.ScheduleDraftValues
import app.tandemforactual.ui.feature.schedules.components.ScheduleEditDraft
import app.tandemforactual.ui.feature.schedules.components.ScheduleUpcomingDates
import kotlin.test.Test
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ScheduleNextDatesTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun theNextDatesReadAsOneSentenceAndFollowTheForm() {
        val today = platformTodayIsoDate()
        val draft = ScheduleEditDraft(ScheduleDraftValues(date = today, frequency = "once"))
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) { ScheduleUpcomingDates(draft, ShortMonths.SKIP) }
        }

        composeTestRule.onNodeWithContentDescription("Next: ${formatLiveDate(today)}").assertExists()
        composeTestRule.onAllNodesWithText("Next dates").assertCountEquals(0)

        composeTestRule.runOnIdle { draft.dateDraft = "2001-01-01" }
        composeTestRule.onNodeWithContentDescription("No upcoming dates").assertExists()
    }

    @Test
    fun theNextDatesFollowTheRuleOfTheBudget() {
        val draft = ScheduleEditDraft(ScheduleDraftValues(date = "2099-01-31", frequency = "monthly"))
        val rule = mutableStateOf(ShortMonths.SKIP)
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) { ScheduleUpcomingDates(draft, rule.value) }
        }

        val skipped = formatLiveDate("2099-03-31")
        val clamped = formatLiveDate("2099-02-28")
        composeTestRule.onNodeWithContentDescription(skipped, substring = true).assertExists()
        composeTestRule.onAllNodesWithContentDescription(clamped, substring = true).assertCountEquals(0)
        composeTestRule.runOnIdle { rule.value = ShortMonths.LAST_DAY }
        composeTestRule.onNodeWithContentDescription(clamped, substring = true).assertExists()
    }
}
