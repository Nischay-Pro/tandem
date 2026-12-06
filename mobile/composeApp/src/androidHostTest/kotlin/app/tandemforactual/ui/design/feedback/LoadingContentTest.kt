package app.tandemforactual.ui.design.feedback

import androidx.compose.material.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class LoadingContentTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun aMissingValueIsLoadingAndAnEmptyOneIsEmpty() {
        assertEquals(LoadState.Loading, LoadState.of<List<Int>>(null))
        assertEquals(LoadState.Empty, LoadState.of(emptyList<Int>()) { it.isEmpty() })
        assertEquals(LoadState.Ready(listOf(1)), LoadState.of(listOf(1)) { it.isEmpty() })
    }

    @Test
    fun aNewValueStaysInTheSameSlotButAnErrorMovesOn() {
        assertEquals(LoadState.Ready(1).slot, LoadState.Ready(2).slot)
        assertNotEquals(LoadState.Ready(1).slot, LoadState.Error(IllegalStateException("Offline")).slot)
        assertNotEquals(LoadState.Loading.slot, LoadState.Empty.slot)
    }

    @Test
    fun eachStateFillsItsOwnSlot() {
        var state by mutableStateOf<LoadState<String>>(LoadState.Loading)
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = false) {
                LoadingContent(
                    state,
                    loading = { Text("Loading rows") },
                    empty = { Text("Nothing yet") },
                    error = { Text("Failed") },
                ) { Text("Value $it") }
            }
        }
        composeTestRule.onNodeWithText("Loading rows").assertExists()

        state = LoadState.Ready("one")
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Loading rows").assertDoesNotExist()
        composeTestRule.onNodeWithText("Value one").assertExists()

        state = LoadState.Ready("two")
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Value two").assertExists()

        state = LoadState.Error(IllegalStateException("Offline"))
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Failed").assertExists()

        state = LoadState.Empty
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Nothing yet").assertExists()
    }

    @Test
    fun theDefaultErrorSlotShowsPlainWordsInsteadOfTheMessage() {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                LoadingContent<String>(LoadState.Error(IllegalStateException("SQLiteException: database is locked"))) { Text(it) }
            }
        }
        composeTestRule.onNodeWithText("Tandem couldn’t load this. Try again in a moment.").assertExists()
        composeTestRule.onNodeWithText("database is locked", substring = true).assertDoesNotExist()
    }
}
