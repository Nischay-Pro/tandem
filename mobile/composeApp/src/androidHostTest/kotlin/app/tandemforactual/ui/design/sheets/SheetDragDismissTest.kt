package app.tandemforactual.ui.design.sheets

import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.core.SHEET_SCRIM_ALPHA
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

    private fun showListSheet(
        list: LazyListState,
        drag: SheetDragState,
    ) {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                TandemTaskSheet(visible = true, onDismissRequest = { dismissed++ }, onDismissed = {}, drag = drag) {
                    SheetCard(Modifier.testTag(SHEET_TAG), scrollBody = false, header = { Text("Drag handle") }) {
                        LazyColumn(Modifier.height(300.dp).testTag(LIST_TAG), state = list) {
                            items(60) { Text("Line $it", Modifier.height(40.dp)) }
                        }
                    }
                }
            }
        }
    }

    @Test
    fun aScrolledListScrollsBackBeforeTheSheetMoves() {
        val list = LazyListState(firstVisibleItemIndex = 3)
        val drag = SheetDragState()
        showListSheet(list, drag)

        composeTestRule.onNodeWithTag(LIST_TAG).performTouchInput {
            down(center)
            repeat(4) { moveBy(Offset(0f, 10f)) }
        }
        composeTestRule.waitForIdle()
        assertTrue(list.firstVisibleItemIndex < 3 || list.firstVisibleItemScrollOffset > 0)
        assertEquals(0f, drag.offset)

        composeTestRule.onNodeWithTag(LIST_TAG).performTouchInput { repeat(40) { moveBy(Offset(0f, 20f)) } }
        composeTestRule.waitForIdle()
        assertEquals(0, list.firstVisibleItemIndex)
        assertEquals(0, list.firstVisibleItemScrollOffset)
        assertTrue(drag.offset > 0f)

        composeTestRule.onNodeWithTag(LIST_TAG).performTouchInput { up() }
    }

    @Test
    fun theBackdropLightensAsTheSheetIsPulledDown() {
        assertEquals(SHEET_SCRIM_ALPHA, sheetScrimAlpha(shown = 1f, dragFraction = 0f))
        assertEquals(SHEET_SCRIM_ALPHA / 2, sheetScrimAlpha(shown = 1f, dragFraction = 0.5f))
        assertEquals(0f, sheetScrimAlpha(shown = 1f, dragFraction = 1f))
        assertEquals(0f, sheetScrimAlpha(shown = 0f, dragFraction = 0f))

        val drag = SheetDragState()
        showListSheet(LazyListState(), drag)
        composeTestRule.onNodeWithText("Drag handle").performTouchInput {
            down(center)
            repeat(10) { moveBy(Offset(0f, 15f)) }
        }
        composeTestRule.waitForIdle()

        assertTrue(drag.fraction > 0f)
        assertTrue(sheetScrimAlpha(1f, drag.fraction) < SHEET_SCRIM_ALPHA)
        composeTestRule.onNodeWithText("Drag handle").performTouchInput { up() }
    }

    @Test
    fun screenReadersCanStillDismissTheSheet() {
        showListSheet(LazyListState(), SheetDragState())

        composeTestRule
            .onNode(hasAnyDescendant(hasTestTag(SHEET_TAG)) and SemanticsMatcher.keyIsDefined(SemanticsActions.Dismiss))
            .performSemanticsAction(SemanticsActions.Dismiss)

        assertEquals(1, dismissed)
    }

    private companion object {
        const val SHEET_TAG = "drag-sheet"
        const val LIST_TAG = "drag-sheet-list"
    }

    private object NoHaptics : HapticFeedback {
        override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) = Unit
    }
}
