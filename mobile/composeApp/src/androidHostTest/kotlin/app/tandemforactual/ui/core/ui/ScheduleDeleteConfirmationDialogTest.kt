package app.tandemforactual.ui.core.ui

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.LiveScheduleSummary
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import kotlin.test.Test
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ScheduleDeleteConfirmationDialogTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val rent =
        LiveScheduleSummary("rent", "Rent", "2000-01-15", "\"2000-01-15\"", "checking", "Checking", null, -1_000, null, "is", true)

    private fun show(maskNames: Boolean) =
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                CompositionLocalProvider(LocalMaskNames provides maskNames) {
                    ScheduleDeleteConfirmationDialog(TandemMobileSession(TandemApiClient(), null, { 0L }), rent, {}, {})
                }
            }
        }

    @Test
    fun theQuestionNamesTheScheduleWhileNamesAreShown() {
        show(maskNames = false)

        composeTestRule.onNodeWithText("Remove Rent from your schedules?").assertExists()
    }

    @Test
    fun theQuestionGivesTheDueDateInsteadOfTheNameWhileNamesAreHidden() {
        show(maskNames = true)

        composeTestRule.onNode(hasText("Remove the schedule due", substring = true)).assertExists()
        composeTestRule.onAllNodes(hasText("Rent", substring = true)).assertCountEquals(0)
    }
}
