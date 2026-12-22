package app.tandemforactual.ui.core.ui

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.design.buttons.MIN_TOUCH_TARGET
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import kotlin.test.Test
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class NoteSectionTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private fun editor(readOnly: Boolean) = NoteEditor("Month note", "May 2026", "Add a note for May", readOnly) { true }

    private fun show(readOnly: Boolean) {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                NoteSection(
                    "Pay rent early #bills",
                    hideAmounts = false,
                    editor = editor(readOnly),
                    mobileSession = TandemMobileSession(TandemApiClient(), null, { 0L }),
                    budgetId = "budget-1",
                    stateKey = "month-note:budget-1:2026-05",
                )
            }
        }
    }

    @Test
    fun editSitsInAStandardHeaderAndOpensTheEditor() {
        show(readOnly = false)
        val edit = composeTestRule.onNodeWithText("Edit", useUnmergedTree = true)
        val bounds = edit.getUnclippedBoundsInRoot()
        assertTrue(bounds.bottom - bounds.top < MIN_TOUCH_TARGET)
        edit.performClick()
        composeTestRule.onNodeWithText("May 2026").assertExists()
    }

    @Test
    fun cancellingAChangedNoteAsksFirst() {
        show(readOnly = false)
        composeTestRule.onNodeWithText("Edit", useUnmergedTree = true).performClick()
        composeTestRule.onNode(hasSetTextAction()).performTextInput("Also water. ")
        composeTestRule.onNodeWithText("Cancel").performClick()
        composeTestRule.onNodeWithText("Discard changes?").assertExists()
        composeTestRule.onNodeWithText("Discard").performClick()
        composeTestRule.onNodeWithText("May 2026").assertDoesNotExist()
    }

    @Test
    fun aReadOnlyNoteHasNoEdit() {
        show(readOnly = true)
        composeTestRule.onAllNodesWithText("Edit", useUnmergedTree = true).assertCountEquals(0)
    }

    @Test
    fun tagsInTheNoteReadAsTheirName() {
        show(readOnly = true)
        composeTestRule.onNodeWithText("Pay rent early #bills").assertExists()
    }
}
