package app.tandemforactual.ui.feature.transactions

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import app.tandemforactual.ui.core.state.SelectorGroup
import app.tandemforactual.ui.core.state.SelectorItem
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
class SelectorScreenLazyTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val payees = (1..2_000).map { SelectorItem("payee-$it", "Payee $it") }

    @Test
    fun aLongListComposesOnlyTheVisibleChoicesAndSearchFindsAnOffScreenOne() {
        var picked: SelectorItem? = null
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                SelectorScreen(payees, selected = "Payee 1") { picked = it }
            }
        }

        val composed = composeTestRule.onAllNodes(isSelectable()).fetchSemanticsNodes().size
        assertTrue(composed in 1..100, "composed $composed of ${payees.size} choices")
        composeTestRule.onNodeWithText("Payee 1").assertIsSelected()
        composeTestRule.onNodeWithText("Payee 1999").assertDoesNotExist()

        composeTestRule.onNode(hasSetTextAction()).performTextInput("Payee 1999")
        composeTestRule
            .onNode(hasText("Payee 1999") and isSelectable())
            .assertIsDisplayed()
            .assertIsNotSelected()
            .performClick()

        assertEquals("payee-1999", picked?.id)
    }

    @Test
    fun groupTitlesAreHeadingsAboveTheirChoices() {
        val rent = SelectorItem("rent", "Rent")
        val food = SelectorItem("food", "Food")
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                SelectorScreen(
                    listOf(rent, food),
                    selected = "Food",
                    groups = listOf(SelectorGroup("Recent", listOf(food), pinned = true), SelectorGroup("Bills", listOf(rent))),
                ) {}
            }
        }

        composeTestRule.onNode(isHeading() and hasText("Recent")).assertIsDisplayed()
        composeTestRule.onNode(isHeading() and hasText("Bills")).assertIsDisplayed()
        composeTestRule.onNodeWithText("Rent").assertIsDisplayed().assertIsNotSelected()
    }
}
