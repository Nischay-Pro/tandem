@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.design.sheets

import androidx.compose.foundation.layout.Column
import androidx.compose.material.Text
import androidx.compose.material.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DiscardChangesGuardTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private fun show(
        hasChanges: Boolean,
        onDiscard: () -> Unit,
    ) {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                val close = rememberDiscardChangesGuard(hasChanges, onDiscard)
                TextButton(onClick = close) { Text("Close editor") }
            }
        }
    }

    @Test
    fun closingAnUntouchedEditorDoesNotAsk() {
        var closed = 0
        show(hasChanges = false) { closed += 1 }

        composeTestRule.onNodeWithText("Close editor").performClick()

        composeTestRule.onNodeWithText("Discard changes?").assertDoesNotExist()
        assertEquals(1, closed)
    }

    @Test
    fun aFormAsksOnlyWhileItDiffersFromHowItStarted() {
        var closed = 0
        var form by mutableStateOf("first" to "")
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                val close = rememberFormDiscardGuard(form.first, listOf(form.second)) { closed += 1 }
                TextButton(onClick = close) { Text("Close editor") }
            }
        }

        form = "first" to "Rent"
        composeTestRule.onNodeWithText("Close editor").performClick()
        composeTestRule.onNodeWithText("Keep editing").performClick()
        assertEquals(0, closed)

        form = "first" to ""
        composeTestRule.onNodeWithText("Close editor").performClick()
        assertEquals(1, closed)

        form = "second" to "Rent"
        composeTestRule.onNodeWithText("Close editor").performClick()
        assertEquals(2, closed)
    }

    @Test
    fun aRestoredFormStillAsksAboutItsRestoredEdit() {
        var closed = 0
        val restoration = StateRestorationTester(composeTestRule)
        restoration.setContent {
            Themed {
                val text = rememberSaveable { mutableStateOf("") }
                FormButtons(text, rememberFormDiscardGuard("form", listOf(text.value), saved = true) { closed += 1 })
            }
        }

        composeTestRule.onNodeWithText("Type").performClick()
        restoration.emulateSavedInstanceStateRestore()
        composeTestRule.onNodeWithText("Close editor").performClick()

        composeTestRule.onNodeWithText("Discard changes?").assertExists()
        assertEquals(0, closed)
    }

    @Test
    fun aFormThatStartsOverAfterARestoreDoesNotAsk() {
        var closed = 0
        val restoration = StateRestorationTester(composeTestRule)
        restoration.setContent {
            Themed {
                val saved = rememberSaveable { mutableStateOf("") }
                val text = remember { mutableStateOf(saved.value) }
                FormButtons(text, rememberFormDiscardGuard("form", listOf(text.value)) { closed += 1 })
                TextButton(onClick = { saved.value = "Rent" }) { Text("Load") }
            }
        }

        composeTestRule.onNodeWithText("Type").performClick()
        composeTestRule.onNodeWithText("Load").performClick()
        restoration.emulateSavedInstanceStateRestore()
        composeTestRule.onNodeWithText("Close editor").performClick()

        assertEquals(1, closed)
    }

    @Composable
    private fun FormButtons(
        text: MutableState<String>,
        close: () -> Unit,
    ) {
        TextButton(onClick = { text.value += "x" }) { Text("Type") }
        TextButton(onClick = close) { Text("Close editor") }
    }

    @Composable
    private fun Themed(content: @Composable () -> Unit) {
        TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) { Column { content() } }
    }

    @Test
    fun closingWithChangesAsksAndKeepsEditingUntilDiscarded() {
        var closed = 0
        show(hasChanges = true) { closed += 1 }

        composeTestRule.onNodeWithText("Close editor").performClick()
        composeTestRule.onNodeWithText("Discard changes?").assertExists()
        composeTestRule.onNodeWithText("Keep editing").performClick()
        composeTestRule.onNodeWithText("Discard changes?").assertDoesNotExist()
        assertEquals(0, closed)

        composeTestRule.onNodeWithText("Close editor").performClick()
        composeTestRule.onNodeWithText("Discard").performClick()
        composeTestRule.onNodeWithText("Discard changes?").assertDoesNotExist()
        assertEquals(1, closed)
    }
}
