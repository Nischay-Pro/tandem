package app.tandemforactual.ui.design.sheets

import androidx.compose.material.Text
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import app.tandemforactual.ui.design.feedback.TandemHaptics
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w400dp-h800dp")
class SheetDragDismissTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private var dismissed = 0

    private fun showSheet(lines: Int) {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                TandemTaskSheet(visible = true, onDismissRequest = { dismissed++ }, onDismissed = {}) {
                    SheetCard(header = { Text("Drag handle") }) {
                        repeat(lines) { Text("Line $it") }
                    }
                }
            }
        }
    }

    @Test
    fun farOrFastDownwardDragsCloseAndShortOrUpwardOnesDoNot() {
        assertTrue(sheetDragDismisses(offset = 400f, velocity = 0f, height = 1000))
        assertTrue(sheetDragDismisses(offset = 100f, velocity = 3_000f, height = 1000))
        assertFalse(sheetDragDismisses(offset = 200f, velocity = 0f, height = 1000))
        assertFalse(sheetDragDismisses(offset = 50f, velocity = 3_000f, height = 1000))
        assertFalse(sheetDragDismisses(offset = 400f, velocity = -3_000f, height = 1000))
        assertFalse(sheetDragDismisses(offset = 0f, velocity = 3_000f, height = 1000))
        assertFalse(sheetDragDismisses(offset = 400f, velocity = 0f, height = 0))
    }

    @Test
    fun dragStateFollowsTheFingerButNotAboveItsRestingPlace() {
        val state = SheetDragState().apply { height = 1000 }
        val haptics = TandemHaptics(NoHaptics, enabled = false)

        assertEquals(0f, state.drag(-50f, haptics))
        assertEquals(250f, state.drag(250f, haptics))
        assertEquals(0.25f, state.fraction)
        state.reset()
        assertEquals(0f, state.offset)
    }

    @Test
    fun aLongPullDownClosesTheSheet() {
        showSheet(lines = 3)

        composeTestRule.onNodeWithText("Drag handle").performTouchInput { swipeDown(centerY, centerY + 1_200f) }
        composeTestRule.waitForIdle()

        assertEquals(1, dismissed)
    }

    @Test
    fun aShortSlowPullSpringsBack() {
        showSheet(lines = 3)

        composeTestRule.onNodeWithText("Drag handle").performTouchInput { swipeDown(centerY, centerY + 40f, durationMillis = 1_000) }
        composeTestRule.waitForIdle()

        assertEquals(0, dismissed)
    }

    @Test
    fun aPullOnTheListAtItsTopIsHandedToTheSheet() {
        showSheet(lines = 3)

        composeTestRule.onNodeWithText("Line 1").performTouchInput { swipeDown(centerY, centerY + 1_200f) }
        composeTestRule.waitForIdle()

        assertEquals(1, dismissed)
    }

    @Test
    fun aScrolledListScrollsBackBeforeTheSheetMoves() {
        showSheet(lines = 60)
        composeTestRule.onNodeWithTag(SHEET_CARD_BODY_TAG).performScrollToNode(hasText("Line 59"))

        composeTestRule.onNodeWithText("Line 59").performTouchInput { swipeDown(centerY, centerY + 60f, durationMillis = 1_000) }
        composeTestRule.waitForIdle()

        assertEquals(0, dismissed)
    }

    @Test
    fun screenReadersCanStillDismissTheSheet() {
        showSheet(lines = 3)

        composeTestRule
            .onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.Dismiss))
            .onFirst()
            .performSemanticsAction(SemanticsActions.Dismiss)

        assertEquals(1, dismissed)
    }

    private object NoHaptics : HapticFeedback {
        override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) = Unit
    }
}
