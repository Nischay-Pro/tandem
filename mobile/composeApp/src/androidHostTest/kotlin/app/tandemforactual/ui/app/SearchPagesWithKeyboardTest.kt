@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.app

import androidx.compose.foundation.layout.Column
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.core.state.SelectorItem
import app.tandemforactual.ui.design.sheets.ChoiceSheet
import app.tandemforactual.ui.design.templates.LocalSearchPageHost
import app.tandemforactual.ui.design.templates.SearchPageHost
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.LocalKeyboardInsetOverride
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.feature.settings.SettingsSearchField
import app.tandemforactual.ui.feature.transactions.SelectorScreen
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val KEYBOARD_PX = 300
private const val WINDOW_HEIGHT_DP = 360
private val PAYEES =
    listOf(
        "Trader Joe's",
        "Aldi Nord",
        "Rewe City",
        "Corner Bakery",
        "Shell Station",
        "City Pharmacy",
        "Electric Company",
        "Water Utility",
        "Gym Membership",
        "Book Store",
    )

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w800dp-h360dp-land")
class SearchPagesWithKeyboardTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val hidesHeader = mutableStateOf(false)
    private var wentBack = 0

    private fun show(content: @Composable () -> Unit) {
        composeTestRule.setContent {
            CompositionLocalProvider(
                LocalKeyboardInsetOverride provides KEYBOARD_PX,
                LocalSearchPageHost provides SearchPageHost(hidesHeader) { wentBack += 1 },
            ) {
                TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) { content() }
            }
        }
        composeTestRule.waitForIdle()
    }

    private fun assertFieldAndOneResultShow(result: String) {
        val limit = WINDOW_HEIGHT_DP.dp
        composeTestRule.onNode(hasSetTextAction()).assertIsDisplayed()
        composeTestRule.onNodeWithText(result).assertIsDisplayed()
        assertTrue(composeTestRule.onNodeWithText(result).getUnclippedBoundsInRoot().bottom <= limit)
    }

    @Test
    fun aPayeePageShowsItsFieldAndAResultAndAsksForItsTitleBarToGo() {
        show {
            SelectorScreen(
                values = PAYEES.map { SelectorItem(it, it) },
                selected = "",
                searchLabel = "Search payees",
                searchPlaceholder = "Find a payee",
                onSelect = {},
            )
        }

        assertFieldAndOneResultShow("Trader Joe's")
        assertTrue(hidesHeader.value)
        composeTestRule.onNodeWithContentDescription("Back").assertIsDisplayed()
    }

    @Test
    fun theBackArrowBesideTheFieldGoesBack() {
        show {
            SelectorScreen(
                values = (1..12).map { SelectorItem("a$it", "Joint checking $it") },
                selected = "",
                onSelect = {},
            )
        }

        composeTestRule.onNodeWithContentDescription("Back").performClick()

        assertEquals(1, wentBack)
    }

    @Test
    fun theSettingsSearchShowsItsFieldAndAResult() {
        show {
            Column {
                SettingsSearchField("", {})
                Text("Appearance")
            }
        }

        assertFieldAndOneResultShow("Appearance")
    }

    @Test
    fun aChoiceSheetShowsItsFieldAndAResult() {
        show {
            ChoiceSheet(
                title = "Accounts",
                options = (1..12).map { "id$it" to "Account $it" },
                initial = emptySet(),
                onDismiss = {},
                onDone = {},
            )
        }

        assertFieldAndOneResultShow("Account 1")
    }
}
