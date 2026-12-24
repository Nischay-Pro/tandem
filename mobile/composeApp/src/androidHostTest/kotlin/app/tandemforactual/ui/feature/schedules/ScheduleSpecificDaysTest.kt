package app.tandemforactual.ui.feature.schedules

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import app.tandemforactual.ui.core.format.DecimalSeparators
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.templates.ProvideNumberKeypad
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.feature.schedules.components.ScheduleDraftValues
import app.tandemforactual.ui.feature.schedules.components.ScheduleEditDraft
import app.tandemforactual.ui.feature.schedules.components.SchedulePattern
import app.tandemforactual.ui.feature.schedules.components.ScheduleRepeatFields
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ScheduleSpecificDaysTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private fun show(draft: ScheduleEditDraft) {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                ProvideNumberKeypad(DecimalSeparators('.', ',')) { keypad ->
                    Column(
                        Modifier.verticalScroll(rememberScrollState()),
                    ) { ScheduleRepeatFields(AppState(), draft, keypad) }
                }
            }
        }
    }

    private fun monthlyDraft() =
        ScheduleEditDraft(
            ScheduleDraftValues(
                date = "2026-03-15",
                patterns = listOf(SchedulePattern("day", 15), SchedulePattern("FR", -1)),
            ),
        )

    @Test
    fun eachSpecificDayIsAPairOfPickerRowsWithItsFullChoice() {
        show(monthlyDraft())

        composeTestRule.onNodeWithContentDescription("Which: 15th").performScrollTo()
        composeTestRule.onNodeWithContentDescription("Day: Day").performScrollTo()
        composeTestRule.onNodeWithContentDescription("Which: Last").performScrollTo()
        composeTestRule.onNodeWithContentDescription("Day: Friday").performScrollTo()
    }

    @Test
    fun aSpecificDayStaysEditable() {
        val draft = monthlyDraft()
        show(draft)

        composeTestRule.onNodeWithContentDescription("Day: Friday").performScrollTo().performClick()
        composeTestRule.onNodeWithText("Choose Day").assertExists()
        composeTestRule.onNodeWithText("Monday").performClick()

        assertEquals(listOf(SchedulePattern("day", 15), SchedulePattern("MO", -1)), draft.patternsDraft)
    }

    @Test
    fun aSpecificDayCanBeRemoved() {
        val draft = monthlyDraft()
        show(draft)

        composeTestRule.onAllNodesWithContentDescription("Remove day")[0].performScrollTo().performClick()

        assertEquals(listOf(SchedulePattern("FR", -1)), draft.patternsDraft)
    }
}
