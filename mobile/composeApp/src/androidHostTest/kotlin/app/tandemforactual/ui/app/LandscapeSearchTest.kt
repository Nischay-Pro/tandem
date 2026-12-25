@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.app

import androidx.activity.OnBackPressedDispatcher
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.core.format.asUiText
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.MainCloudStatus
import app.tandemforactual.ui.core.ui.ActivitySearchInput
import app.tandemforactual.ui.design.sheets.ChoiceSheet
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.LocalKeyboardInsetOverride
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.design.theme.keyboardCrampsPage
import app.tandemforactual.ui.design.theme.keyboardInsetPx
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Pin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val LANDSCAPE_PHONE = "w923dp-h411dp-land"
private const val KEYBOARD_DP = 200

@RunWith(RobolectricTestRunner::class)
class LandscapeSearchTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private var closed = 0

    private val items =
        listOf("Change history", "Conflicts", "Budget templates", "Plan notes", "Help").map {
            AppMenuItem(Lucide.Pin, it.asUiText(), null, false, false) {}
        }

    private var backDispatcher: OnBackPressedDispatcher? = null
    private var picked: Set<String>? = null
    private var cramped = false
    private var keyboardSeen = 0
    private var keyboardPx = 0

    @Composable
    private fun Keyboard(
        up: Boolean = true,
        content: @Composable () -> Unit,
    ) {
        keyboardPx = if (up) with(LocalDensity.current) { KEYBOARD_DP.dp.roundToPx() } else 0
        CompositionLocalProvider(LocalKeyboardInsetOverride provides keyboardPx) {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                backDispatcher = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
                cramped = keyboardCrampsPage()
                keyboardSeen = keyboardInsetPx()
                content()
            }
        }
    }

    private fun assertShownAboveKeyboard(vararg texts: String) {
        val limit = (411 - KEYBOARD_DP).dp
        texts.forEach {
            composeTestRule.onNodeWithText(it).assertExists()
            assertTrue(composeTestRule.onNodeWithText(it).getUnclippedBoundsInRoot().bottom <= limit, it)
        }
    }

    private fun showMenu(keyboardUp: Boolean = true) {
        composeTestRule.setContent {
            Keyboard(keyboardUp) {
                AppMenu(
                    visible = true,
                    state = AppState(),
                    syncStatus = MainCloudStatus.ERROR,
                    syncCaption = null,
                    syncUpdateAvailable = false,
                    items = items,
                    onClose = { closed += 1 },
                    onBudgetSettings = {},
                    onSwitchBudget = {},
                    onSyncCenter = {},
                    onAbout = {},
                    onLicenses = {},
                )
            }
        }
    }

    @Test
    @Config(qualifiers = LANDSCAPE_PHONE)
    fun twoMenuSearchResultsShowAboveTheKeyboard() {
        showMenu()

        composeTestRule.onNode(hasSetTextAction()).performTextInput("c")

        assertTrue(cramped, "the page should count as cramped with the keyboard up")
        assertEquals(keyboardPx, keyboardSeen)
        assertShownAboveKeyboard("Change history", "Conflicts")
    }

    @Test
    @Config(qualifiers = "w923dp-h211dp-land")
    fun twoPickerChoicesShowInAWindowReallyAsLowAsTheSpaceAboveTheKeyboard() {
        composeTestRule.setContent {
            Keyboard {
                ChoiceSheet(
                    title = "Accounts",
                    options = (1..12).map { "id$it" to "Account $it" },
                    initial = emptySet(),
                    onDismiss = {},
                    onDone = { picked = it },
                )
            }
        }

        assertTrue(cramped, "the picker's page should count as cramped with the keyboard up")
        listOf("Account 1", "Account 2").forEach {
            composeTestRule.onNodeWithText(it).assertIsDisplayed()
        }
        composeTestRule.onNodeWithText("Done").assertIsDisplayed()
        composeTestRule.onNodeWithText("Clear").assertIsDisplayed()
        composeTestRule.onNodeWithText("Accounts").assertIsDisplayed()
        composeTestRule.onNode(SemanticsMatcher.expectValue(SemanticsProperties.PaneTitle, "Accounts")).assertExists()
        composeTestRule.onNodeWithText("Account 1").performClick()
        composeTestRule.onNodeWithText("Done").performClick()
        assertEquals(setOf("id1"), picked)
    }

    @Test
    @Config(qualifiers = "w360dp-h300dp")
    fun aTightCompactPickerKeepsEveryControlAndAnOptionInView() {
        composeTestRule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 2f)) {
                TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                    ChoiceSheet(
                        title = "Accounts",
                        options = (1..30).map { "id$it" to "Account $it" },
                        initial = emptySet(),
                        onDismiss = {},
                        onDone = {},
                    )
                }
            }
        }

        composeTestRule.onNode(hasSetTextAction()).assertIsDisplayed()
        listOf("Clear", "Done", "Account 1").forEach { composeTestRule.onNodeWithText(it).assertIsDisplayed() }
        composeTestRule.onNodeWithContentDescription("Close").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w923dp-h300dp-land")
    fun aPickerWhoseTitleChangesWhileOpenStillFilters() {
        var title by mutableStateOf("Accounts")
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                ChoiceSheet(
                    title = title,
                    options = (1..30).map { "id$it" to "Account $it" },
                    initial = emptySet(),
                    onDismiss = {},
                    onDone = {},
                )
            }
        }
        composeTestRule.runOnIdle { title = "Other accounts" }
        composeTestRule.waitForIdle()

        composeTestRule.onNode(hasSetTextAction()).performTextInput("Account 3")

        composeTestRule.onNodeWithText("Account 2").assertDoesNotExist()
        composeTestRule.onNodeWithText("Account 30").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = LANDSCAPE_PHONE)
    fun theActivitySearchRowLeavesRoomForResultsAboveTheKeyboard() {
        composeTestRule.setContent {
            Keyboard {
                Column {
                    ActivitySearchInput(value = "", onValueChange = {})
                    Text("Result one", Modifier.height(48.dp))
                    Text("Result two", Modifier.height(48.dp))
                }
            }
        }

        assertTrue(cramped)
        assertShownAboveKeyboard("Result one", "Result two")
    }

    @Test
    @Config(qualifiers = LANDSCAPE_PHONE)
    fun backClearsTheSearchBeforeItClosesTheMenu() {
        showMenu(keyboardUp = false)
        composeTestRule.onNode(hasSetTextAction()).performTextInput("conf")
        composeTestRule.onNodeWithText("Conflicts").assertExists()

        composeTestRule.runOnUiThread { checkNotNull(backDispatcher).onBackPressed() }
        composeTestRule.waitForIdle()

        assertEquals(0, closed)
        composeTestRule.onNodeWithText("conf").assertDoesNotExist()
        composeTestRule.onNodeWithText("Conflicts").assertDoesNotExist()
        composeTestRule.onNodeWithText("All features").assertExists()

        composeTestRule.runOnUiThread { checkNotNull(backDispatcher).onBackPressed() }
        composeTestRule.waitForIdle()

        assertEquals(1, closed)
    }
}
