package app.tandemforactual.ui.feature.insights

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import app.tandemforactual.data.planning.AccountKind
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveAccountSummary
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import kotlin.test.Test
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CashFlowScreenTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val checking = LiveAccountSummary("checking", "Checking", 10_000, AccountKind.BANK, false)

    @Test
    fun shorteningTheHorizonClearsAPointPickedBeyondIt() {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                CashFlowScreen(AppState(), listOf(checking), emptyList())
            }
        }

        composeTestRule.onNodeWithText("90 days").performClick()
        val chart = composeTestRule.onNodeWithContentDescription("Projected balance for the next 90 days")
        chart.performSemanticsAction(SemanticsActions.SetProgress) { action ->
            assertTrue(action?.invoke(80f) == true)
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("30 days").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("In 30 days").assertExists()
    }
}
