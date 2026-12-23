package app.tandemforactual.ui.design.rows

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import app.tandemforactual.ui.core.QUEUED_STATUS
import app.tandemforactual.ui.core.ui.TransactionSyncChip
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class RowStatusTagTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun tagShowsItsWholeLabel() {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) { RowStatusTag("Waiting", Color.Yellow) }
        }

        composeTestRule.onNodeWithText("Waiting").assertExists()
    }

    @Test
    fun aWaitingChangeUsesTheSameTag() {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) { TransactionSyncChip(QUEUED_STATUS) }
        }

        composeTestRule.onNodeWithText("Waiting").assertExists()
    }
}
