@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.SelectorItem
import app.tandemforactual.ui.design.sheets.ChoiceSheet
import app.tandemforactual.ui.design.templates.LocalSearchPageHost
import app.tandemforactual.ui.design.templates.SearchPageHost
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.LocalKeyboardInsetOverride
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.feature.settings.SettingsSearchField
import app.tandemforactual.ui.feature.settings.SettingsSearchResults
import app.tandemforactual.ui.feature.settings.SettingsSearchScope
import app.tandemforactual.ui.feature.transactions.SelectorScreen
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val KEYBOARD_PX = 200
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
                TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                    Box(Modifier.height(roomAboveKeyboard())) { content() }
                }
            }
        }
        composeTestRule.waitForIdle()
    }

    private fun roomAboveKeyboard(): Dp = WINDOW_HEIGHT_DP.dp - with(composeTestRule.density) { KEYBOARD_PX.toDp() }

    private fun assertFieldAndOneResultShow(result: SemanticsMatcher) {
        val limit = roomAboveKeyboard()
        for (node in listOf(composeTestRule.onNode(hasSetTextAction()), composeTestRule.onAllNodes(result)[0])) {
            node.assertIsDisplayed()
            val bounds = node.getUnclippedBoundsInRoot()
            assertTrue(bounds.top >= 0.dp && bounds.bottom <= limit, "$bounds does not lie above the keyboard at $limit")
        }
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

        assertFieldAndOneResultShow(hasText("Trader Joe's"))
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
        val scope =
            SettingsSearchScope(watch = false, budget = true, recoveryKey = false, receipts = false, resetPersonalization = false)
        val navigation =
            AppNavigation(open = {}, reset = {}, replaceTop = {}, newTransaction = {}, selectTab = {}, back = {}, backToList = {})
        show {
            Column {
                SettingsSearchField("appear", {})
                SettingsSearchResults("appear", scope, navigation) {}
            }
        }
        composeTestRule.onNode(hasSetTextAction()).performClick()
        composeTestRule.waitForIdle()

        assertFieldAndOneResultShow(hasText("Appearance") and hasClickAction())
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

        composeTestRule.onNode(hasSetTextAction()).assertIsDisplayed()
        composeTestRule.onNodeWithText("Account 1").assertIsDisplayed()
        assertTrue(composeTestRule.onNodeWithText("Account 1").getUnclippedBoundsInRoot().bottom <= WINDOW_HEIGHT_DP.dp)
    }
}
