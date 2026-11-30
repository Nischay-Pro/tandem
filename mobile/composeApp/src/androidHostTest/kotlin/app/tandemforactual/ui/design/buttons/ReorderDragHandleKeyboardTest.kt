@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.design.buttons

import androidx.compose.foundation.layout.Column
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performSemanticsAction
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ReorderDragHandleKeyboardTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun focusedHandleMovesItemWithArrowKeys() {
        val moves = mutableListOf<String>()
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                Column {
                    ReorderDragHandle(
                        itemName = "Rent",
                        enabled = true,
                        canMoveUp = true,
                        canMoveDown = true,
                        onMoveUp = { moves += "up" },
                        onMoveDown = { moves += "down" },
                    )
                }
            }
        }

        val handle = composeTestRule.onNodeWithContentDescription("Reorder Rent. Use the up or down arrow key, or drag to move it.")
        handle.performSemanticsAction(SemanticsActions.RequestFocus) { action ->
            assertTrue(action?.invoke() == true)
        }
        handle.performKeyInput {
            keyDown(Key.DirectionUp)
            keyUp(Key.DirectionUp)
            keyDown(Key.DirectionDown)
            keyUp(Key.DirectionDown)
        }

        assertEquals(listOf("up", "down"), moves)
    }

    @Test
    fun unavailableMoveDirectionDoesNotMoveTheItem() {
        val moves = mutableListOf<String>()
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                Column {
                    ReorderDragHandle(
                        itemName = "Rent",
                        enabled = true,
                        canMoveUp = false,
                        canMoveDown = true,
                        onMoveUp = { moves += "up" },
                        onMoveDown = { moves += "down" },
                    )
                }
            }
        }

        val handle = composeTestRule.onNodeWithContentDescription("Reorder Rent. Use the up or down arrow key, or drag to move it.")
        handle.performSemanticsAction(SemanticsActions.RequestFocus) { action ->
            assertTrue(action?.invoke() == true)
        }
        handle.performKeyInput {
            keyDown(Key.DirectionUp)
            keyUp(Key.DirectionUp)
            keyDown(Key.DirectionDown)
            keyUp(Key.DirectionDown)
        }

        assertEquals(listOf("down"), moves)
    }
}
