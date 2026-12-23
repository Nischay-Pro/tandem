package app.tandemforactual.ui.core.ui

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ScheduleActionsWaitNoticeTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val notice = "Post and skip are available once the waiting change syncs."

    private fun show(show: Boolean) {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) { ScheduleActionsWaitNotice(show) }
        }
    }

    @Test
    fun saysWhyThePostAndSkipButtonsAreOffWhileAChangeWaits() {
        show(true)

        composeTestRule.onNodeWithText(notice).assertExists()
    }

    @Test
    fun saysNothingOtherwise() {
        show(false)

        composeTestRule.onNodeWithText(notice).assertDoesNotExist()
    }
}
