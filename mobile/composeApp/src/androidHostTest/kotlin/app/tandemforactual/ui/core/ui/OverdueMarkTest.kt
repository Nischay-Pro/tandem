package app.tandemforactual.ui.core.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import app.tandemforactual.ui.core.format.ENGLISH_TRANSACTION_DATE_LABELS
import app.tandemforactual.ui.core.state.LiveScheduleSummary
import app.tandemforactual.ui.core.state.formatLiveDate
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.ListRowOptions
import app.tandemforactual.ui.design.rows.RowBadge
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.design.theme.tandemPalette
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class OverdueMarkTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private fun schedule(next: String) =
        LiveScheduleSummary("rent", "Rent", next, "\"$next\"", "checking", "Checking", null, -1_000, null, "is", false)

    private var warning: Color? = null

    private fun show(schedule: LiveScheduleSummary): RowBadge? {
        var badge: RowBadge? = null
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                warning = tandemPalette.warning
                badge = scheduleRowBadge(schedule)
                ListRow(
                    schedule.name,
                    scheduleRowSubtitle(schedule, ENGLISH_TRANSACTION_DATE_LABELS),
                    leading = RowLeading.Icon(null),
                    options = ListRowOptions(badge = badge),
                )
            }
        }
        composeTestRule.waitForIdle()
        return badge
    }

    @Test
    fun aSchedulePastItsNextDateIsMarkedOverdueWithTheDateItWasDue() {
        val badge = show(schedule("2000-01-15"))

        assertEquals(RowBadge(null, warning!!, "Overdue"), badge)
        composeTestRule.onNodeWithText("Overdue · due ${formatLiveDate("2000-01-15")} · Checking").assertExists()
        composeTestRule.onNodeWithContentDescription("Overdue").assertExists()
    }

    @Test
    fun aScheduleStillAheadShowsItsDateWithoutAMark() {
        assertNull(show(schedule("2999-01-15")))

        composeTestRule.onNodeWithText("${formatLiveDate("2999-01-15")} · Checking").assertExists()
    }
}
