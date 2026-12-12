package app.tandemforactual.ui.core.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.core.format.platformTodayIsoDate
import app.tandemforactual.ui.core.format.previousIsoDate
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DateQuickPicksTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private fun showPicker(onSelect: (String) -> Unit) {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                DatePickerDialog(visible = true, initialDate = "2026-11-14", onDismiss = {}, onSelect = onSelect)
            }
        }
    }

    @Test
    fun todayPresetPicksToday() {
        var picked: String? = null
        showPicker { picked = it }

        composeTestRule.onNodeWithText("Today").performClick()

        assertEquals(platformTodayIsoDate(), picked)
    }

    @Test
    fun yesterdayPresetPicksTheDayBeforeToday() {
        var picked: String? = null
        showPicker { picked = it }

        composeTestRule.onNodeWithText("Yesterday").assertIsDisplayed().performClick()

        assertEquals(previousIsoDate(platformTodayIsoDate()), picked)
    }

    @Test
    fun dayStepButtonsMoveOneDayEachWay() {
        var date by mutableStateOf("2026-12-31")
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                Row { DayStepButtons(date) { date = it } }
            }
        }

        composeTestRule.onNodeWithContentDescription("Next day").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()
        assertEquals("2027-01-01", date)

        composeTestRule.onNodeWithContentDescription("Previous day").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithContentDescription("Previous day").performClick()
        composeTestRule.waitForIdle()
        assertEquals("2026-12-30", date)
    }

    @Test
    fun steppingCrossesMonthsYearsAndLeapDays() {
        assertEquals("2028-02-29", stepIsoDate("2028-02-28", 1, "2026-01-01"))
        assertEquals("2028-03-01", stepIsoDate("2028-02-29", 1, "2026-01-01"))
        assertEquals("2026-02-28", stepIsoDate("2026-03-01", -1, "2026-01-01"))
        assertEquals("2025-12-31", stepIsoDate("2026-01-01", -1, "2026-05-05"))
    }

    @Test
    fun aDateThatIsNotIsoStepsFromToday() {
        assertEquals("2026-05-06", stepIsoDate("Today", 1, "2026-05-05"))
        assertEquals("2026-05-04", stepIsoDate("", -1, "2026-05-05"))
    }

    private fun showDateField(
        width: Dp,
        initial: String?,
        onChange: (String?) -> Unit,
    ) {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                var date by remember { mutableStateOf(initial) }
                Box(Modifier.width(width)) {
                    DateField("Claim by", date, "No deadline") {
                        date = it
                        onChange(it)
                    }
                }
            }
        }
    }

    @Test
    fun everyDateFieldStepsADayEachWay() {
        var picked: String? = null
        showDateField(400.dp, "2026-03-01") { picked = it }

        composeTestRule.onNodeWithContentDescription("Previous day").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()
        assertEquals("2026-02-28", picked)

        composeTestRule.onNodeWithContentDescription("Next day").performClick()
        composeTestRule.onNodeWithContentDescription("Next day").performClick()
        composeTestRule.waitForIdle()
        assertEquals("2026-03-02", picked)
    }

    @Test
    fun aNarrowDateFieldKeepsItsSteppers() {
        var picked: String? = null
        showDateField(160.dp, "2026-03-01") { picked = it }

        composeTestRule.onNodeWithContentDescription("Next day").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()
        assertEquals("2026-03-02", picked)
    }

    @Test
    fun anEmptyDateFieldHasNoSteppers() {
        showDateField(400.dp, null) {}

        composeTestRule.onNodeWithText("No deadline").assertIsDisplayed()
        composeTestRule.onAllNodesWithContentDescription("Next day").assertCountEquals(0)
        composeTestRule.onAllNodesWithContentDescription("Previous day").assertCountEquals(0)
    }
}
