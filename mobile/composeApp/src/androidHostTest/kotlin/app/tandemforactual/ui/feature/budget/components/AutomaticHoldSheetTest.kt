package app.tandemforactual.ui.feature.budget.components

import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.presentBudgetAssignment
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import kotlin.test.Test
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The hold sheet's choices, which follow the "To Budget" menu in Actual. */
@RunWith(RobolectricTestRunner::class)
class AutomaticHoldSheetTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun anAutomaticHoldCanOnlyBeDisabled() {
        show(figures(held = 300_000, byHand = 0, auto = 300_000))

        composeTestRule.onNodeWithText("Held for next month").assertExists()
        composeTestRule.onNodeWithText("Disable current auto hold").assertExists()
        assertMissing("Hold for next month", "Hold amount", "Release all")
    }

    @Test
    fun aHoldByHandOverAnAutomaticOneCanOnlyBeReleased() {
        show(figures(held = 20_000, byHand = 20_000, auto = 300_000))

        composeTestRule.onNodeWithText("Release all").assertExists()
        assertMissing("Hold for next month", "Hold amount", "Disable current auto hold")
    }

    @Test
    fun withoutAnAutomaticHoldMoreCanBeHeldByHand() {
        show(figures(held = 20_000, byHand = 20_000, auto = 0))

        composeTestRule.onNodeWithText("Hold for next month").assertExists()
        composeTestRule.onNodeWithText("Hold amount").assertExists()
        composeTestRule.onNodeWithText("Release all").assertExists()
        assertMissing("Disable current auto hold")
    }

    private fun assertMissing(vararg texts: String) = texts.forEach { composeTestRule.onAllNodesWithText(it).assertCountEquals(0) }

    private fun figures(
        held: Long,
        byHand: Long,
        auto: Long,
    ) = HoldSheetFigures(50_000, presentBudgetAssignment(50_000), held, heldPending = false, heldByHandMinor = byHand, autoHeldMinor = auto)

    private fun show(figures: HoldSheetFigures) {
        val session = TandemMobileSession(TandemApiClient(), null, { 0L })
        val hold =
            HoldSheetState(
                mutableStateOf(true),
                mutableStateOf(true),
                mutableStateOf(0L),
                mutableStateOf(false),
                mutableStateOf(null),
                mutableStateOf(null),
                mutableStateOf(false),
                mutableStateOf(null),
            )
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                HoldForNextMonthSheet(hold, AppState(), session, figures, rememberCoroutineScope())
            }
        }
        composeTestRule.waitForIdle()
    }
}
