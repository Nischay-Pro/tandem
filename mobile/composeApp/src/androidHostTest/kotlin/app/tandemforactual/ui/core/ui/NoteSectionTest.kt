@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.design.buttons.MIN_TOUCH_TARGET
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class NoteSectionTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private var note by mutableStateOf("Pay rent early #bills")
    private var namesHidden by mutableStateOf(false)
    private val saved = mutableListOf<String>()
    private val session = TandemMobileSession(TandemApiClient(), null, { 0L })
    private val field get() = composeTestRule.onNode(hasSetTextAction())

    private fun editor(readOnly: Boolean) =
        NoteEditor("Month note", "May 2026", "Add a note for May", readOnly) {
            saved += it
            true
        }

    @Composable
    private fun Section(readOnly: Boolean) {
        TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
            CompositionLocalProvider(LocalMaskNames provides namesHidden) {
                NoteSection(
                    note,
                    hideAmounts = false,
                    editor = editor(readOnly),
                    mobileSession = session,
                    budgetId = "budget-1",
                    stateKey = "month-note:budget-1:2026-05",
                )
            }
        }
    }

    private fun show(readOnly: Boolean) = composeTestRule.setContent { Section(readOnly) }

    private fun openEditor() {
        composeTestRule.onNodeWithText("Edit", useUnmergedTree = true).performClick()
        composeTestRule.waitForIdle()
    }

    private fun changeElsewhere(text: String) {
        composeTestRule.runOnIdle { note = text }
        composeTestRule.waitForIdle()
    }

    private fun tap(label: String) = composeTestRule.onNodeWithText(label).performClick()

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
    fun savingAnEditedNoteSavesItWithoutAsking() {
        show(readOnly = false)
        openEditor()
        field.performTextReplacement("Pay rent late")
        tap("Save")

        composeTestRule.onNodeWithText("May 2026").assertDoesNotExist()
        assertEquals(listOf("Pay rent late"), saved)
    }

    @Test
    fun anUntouchedDraftFollowsANoteThatChangesElsewhere() {
        show(readOnly = false)
        openEditor()
        changeElsewhere("Newer note")

        field.assertTextContains("Newer note")
        composeTestRule.onNodeWithText("Save").assertIsNotEnabled()
        tap("Cancel")
        composeTestRule.onNodeWithText("Discard changes?").assertDoesNotExist()
        composeTestRule.onNodeWithText("May 2026").assertDoesNotExist()
    }

    @Test
    fun anEditedDraftAsksBeforeItReplacesANewerNote() {
        show(readOnly = false)
        openEditor()
        field.performTextReplacement("Mine")
        changeElsewhere("Newer note")
        field.assertTextContains("Mine")

        tap("Save")
        composeTestRule.onNodeWithText("This note has changed").assertExists()
        tap("Keep editing")
        composeTestRule.onNodeWithText("This note has changed").assertDoesNotExist()
        assertEquals(emptyList(), saved)

        tap("Save")
        tap("Replace it")
        composeTestRule.onNodeWithText("May 2026").assertDoesNotExist()
        assertEquals(listOf("Mine"), saved)
    }

    @Test
    fun hiddenNamesMaskTheNoteButTheNewerNoteStaysReadable() {
        namesHidden = true
        show(readOnly = false)
        composeTestRule.onNodeWithText("Pay rent early #bills").assertDoesNotExist()
        composeTestRule.onNodeWithText("•••••").assertExists()
        openEditor()
        field.performTextReplacement("Mine")
        changeElsewhere("Rent for Marisol")
        tap("Save")
        composeTestRule.onNodeWithText("Rent for Marisol").assertExists()
    }

    @Test
    fun aDraftThatAlreadyMatchesTheNewerNoteClosesWithoutAsking() {
        show(readOnly = false)
        openEditor()
        field.performTextReplacement("Same")
        changeElsewhere("Same")

        composeTestRule.onNodeWithText("Save").assertIsNotEnabled()
        tap("Cancel")
        composeTestRule.onNodeWithText("Discard changes?").assertDoesNotExist()
        composeTestRule.onNodeWithText("May 2026").assertDoesNotExist()
    }

    @Test
    fun aRestoredEditStillAsksBeforeItIsDroppedOrReplacesANewerNote() {
        val restoration = StateRestorationTester(composeTestRule)
        restoration.setContent { Section(readOnly = false) }
        openEditor()
        field.performTextReplacement("Mine")
        composeTestRule.waitForIdle()
        restoration.emulateSavedInstanceStateRestore()
        changeElsewhere("Newer note")

        field.assertTextContains("Mine")
        tap("Cancel")
        composeTestRule.onNodeWithText("Discard changes?").assertExists()
        tap("Keep editing")
        tap("Save")
        composeTestRule.onNodeWithText("This note has changed").assertExists()
        assertEquals(emptyList(), saved)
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
