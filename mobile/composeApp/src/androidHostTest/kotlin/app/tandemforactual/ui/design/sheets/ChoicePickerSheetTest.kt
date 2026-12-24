package app.tandemforactual.ui.design.sheets

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import app.tandemforactual.ui.core.state.SelectorItem
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ChoicePickerSheetTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val payees = listOf(SelectorItem("a", "Corner Market"), SelectorItem("b", "Electric Company"))
    private var chosen: String? = null
    private var created: String? = null

    private fun show() {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                ChoicePickerSheet(
                    true,
                    ChoicePickerContent("Choose payee", "Search payees", "Find a payee", payees),
                    "",
                    { chosen = it.id },
                    {},
                    create = ChoiceCreate({ "Add $it" }) { created = it },
                )
            }
        }
    }

    @Test
    fun aSearchWithNoMatchSaysSoAndOffersToAddTheTypedName() {
        show()
        composeTestRule.onNodeWithText("Find a payee").performTextInput("Hardware Store")
        composeTestRule.onNodeWithText("Add Hardware Store").performClick()
        assertEquals("Hardware Store", created)
    }

    @Test
    fun anExistingNameIsNotOfferedAgainEvenInAnotherCase() {
        show()
        composeTestRule.onNodeWithText("Find a payee").performTextInput("corner market")
        composeTestRule.onNodeWithText("Add corner market").assertDoesNotExist()
        composeTestRule.onNodeWithText("Corner Market").performClick()
        assertEquals("a", chosen)
    }

    @Test
    fun nothingIsOfferedBeforeAnythingIsTyped() {
        show()
        composeTestRule.onNodeWithText("No matches").assertDoesNotExist()
        composeTestRule.onNodeWithText("Electric Company").assertExists()
    }

    @Test
    fun withoutACreateOptionASearchWithNoMatchSaysNoMatches() {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                ChoicePickerSheet(true, ChoicePickerContent("Choose", "Search", "Find", payees), "", {}, {})
            }
        }
        composeTestRule.onNodeWithText("Find").performTextInput("zzz")
        composeTestRule.onNodeWithText("No matches").assertExists()
    }
}
