package app.tandemforactual.ui.feature.retirement

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import app.tandemforactual.data.planning.AgeCutoff
import app.tandemforactual.data.planning.RoomStatus
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import kotlin.test.Test
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PlanRoomStatusTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val figures = RoomFigures("2026", "$0", "$1,500", "$7,000", 1f)

    @Test
    fun overTheLimitSaysByHowMuch() {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                PlanRoomStatus(RoomStatus.Over(150_000), figures)
            }
        }

        composeTestRule.onNodeWithText("Over the limit in 2026").assertExists()
        composeTestRule.onNodeWithText("$1,500").assertExists()
        composeTestRule.onNodeWithText("$7,000").assertExists()
        composeTestRule.onNodeWithText("Room left in 2026").assertDoesNotExist()
        composeTestRule
            .onNodeWithText("Paying in more than the limit can bring a tax charge. Check the plan’s rules for fixing an excess.")
            .assertExists()
    }

    @Test
    fun anAgeCutoffShowsWhyInPlaceOfTheLimit() {
        var status by mutableStateOf<RoomStatus>(RoomStatus.Cutoff(AgeCutoff.TFSA_BEFORE_18))
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) { PlanRoomStatus(status, figures) }
        }

        composeTestRule.onNodeWithText("No room yet: TFSA room starts in the year you turn 18.").assertExists()
        composeTestRule.onNodeWithText("Your limit").assertDoesNotExist()
        composeTestRule.onNodeWithText("$7,000").assertDoesNotExist()

        status = RoomStatus.Cutoff(AgeCutoff.LISA_FROM_50)
        composeTestRule.onNodeWithText("You can’t pay in from age 50.").assertExists()

        status = RoomStatus.Closed
        composeTestRule
            .onNodeWithText(
                "No new room: an FHSA’s participation period ends with the year of its 15th anniversary or the year you turn 71.",
            ).assertExists()
        composeTestRule.onNodeWithText("Your limit").assertDoesNotExist()

        status = RoomStatus.Open
        composeTestRule.onNodeWithText("Room left in 2026").assertExists()
        composeTestRule.onNodeWithText("Your limit").assertExists()
    }
}
