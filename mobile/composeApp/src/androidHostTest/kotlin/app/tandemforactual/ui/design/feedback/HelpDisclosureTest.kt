package app.tandemforactual.ui.design.feedback

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class HelpDisclosureTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun theAnswerStaysHiddenUntilTheQuestionIsTappedAndHidesAgain() {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                HelpDisclosure("Which password is this?", "The one you use for Actual on the web.")
            }
        }
        composeTestRule.onAllNodesWithText("The one you use for Actual on the web.").assertCountEquals(0)

        composeTestRule.onNodeWithText("Which password is this?").performClick()
        composeTestRule.onNodeWithText("The one you use for Actual on the web.").assertExists()
        composeTestRule
            .onNode(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Expanded"))
            .assertExists()

        composeTestRule.onNodeWithText("Which password is this?").performClick()
        composeTestRule.onAllNodesWithText("The one you use for Actual on the web.").assertCountEquals(0)
        composeTestRule
            .onNode(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Collapsed"))
            .assertExists()
    }
}
