package app.tandemforactual.ui.design.feedback

import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.semantics.LiveRegionMode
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
import com.composables.icons.lucide.Inbox
import com.composables.icons.lucide.Lucide
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class EmptyStateTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private fun show(content: @Composable () -> Unit) {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true, content = content)
        }
    }

    @Test
    fun theDefaultButtonRunsItsAction() {
        var added = 0
        show { EmptyState("No accounts", "Add one to start.", actionLabel = "Add account", onAction = { added++ }) }

        composeTestRule.onNodeWithText("No accounts").assertExists()
        composeTestRule.onNodeWithText("Add one to start.").assertExists()
        composeTestRule.onNodeWithText("Add account").performClick()
        assertEquals(1, added)
    }

    @Test
    fun aCentredStateWithAnIconShowsItsOwnAction() {
        show {
            EmptyState("Inbox zero", icon = Lucide.Inbox, centered = true, actionLabel = "Ignored", onAction = {}) {
                Text("Custom action")
            }
        }

        composeTestRule.onNodeWithText("Inbox zero").assertExists()
        composeTestRule.onNodeWithText("Custom action").assertExists()
        composeTestRule.onAllNodesWithText("Ignored").assertCountEquals(0)
    }

    @Test
    fun anActionLabelWithoutAnActionShowsNoButton() {
        show { EmptyState("Nothing yet", actionLabel = "Add") }

        composeTestRule.onAllNodesWithText("Add").assertCountEquals(0)
    }

    @Test
    fun theCardKeepsItsTitleAndMessage() {
        show { EmptyStateCard("No bills", "Scheduled bills show here.") }

        composeTestRule.onNodeWithText("No bills").assertExists()
        composeTestRule.onNodeWithText("Scheduled bills show here.").assertExists()
    }

    @Test
    fun anErrorAnnouncesItselfAndRetries() {
        var retries = 0
        show { ErrorState("Couldn’t load accounts.", onRetry = { retries++ }, title = "Something went wrong") }

        composeTestRule.onNodeWithText("Something went wrong").assertExists()
        composeTestRule
            .onNode(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite))
            .assertExists()
        composeTestRule.onNodeWithText("Try again").performClick()
        assertEquals(1, retries)
    }

    @Test
    fun anErrorWithoutRetryOffersNoButton() {
        show { ErrorState("This report isn’t available offline.", onRetry = null) }

        composeTestRule.onNodeWithText("This report isn’t available offline.").assertExists()
        composeTestRule.onAllNodesWithText("Try again").assertCountEquals(0)
    }
}
