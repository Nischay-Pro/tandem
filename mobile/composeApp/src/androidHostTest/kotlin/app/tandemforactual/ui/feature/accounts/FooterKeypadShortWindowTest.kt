@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.accounts

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.ui.core.AMOUNT_KEYPAD_TAG
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.numberFieldText
import app.tandemforactual.ui.pressNumber
import kotlin.test.Test
import kotlin.test.assertNotEquals
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val LANDSCAPE = "en-rUS-w923dp-h411dp"
private const val SMALL = "en-rUS-w320dp-h470dp"
private const val KEYS = "1234567890"

/** A keypad in the buttons of a sheet or dialog, in windows too short for header, keypad and buttons together, at text size 2.0. */
@RunWith(RobolectricTestRunner::class)
class FooterKeypadShortWindowTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val session = TandemMobileSession(TandemApiClient(), null, { 0L })

    private fun show(content: @Composable () -> Unit) {
        composeTestRule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale = 2f)) {
                TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) { content() }
            }
        }
        composeTestRule.waitForIdle()
    }

    private fun addAccount() =
        show {
            val sheet =
                AddAccountSheetState(
                    mutableStateOf(true),
                    mutableStateOf(""),
                    mutableStateOf(false),
                    mutableStateOf(""),
                    mutableStateOf(""),
                    mutableStateOf(""),
                )
            AddAccountSheet(sheet, AppState(), session)
        }

    private fun updateBalance() = show { AccountBalanceDialog(true, AppState(), 1_000L, false, onDismiss = {}, onSave = {}) }

    private fun press(description: String) =
        composeTestRule.onNode(hasContentDescription(description) and hasClickAction()).performScrollTo().performClick()

    private fun everyKeyCanBePressed(field: String) {
        composeTestRule.pressNumber(field, "1")
        KEYS.forEach { key ->
            val before = composeTestRule.numberFieldText(field)
            press(key.toString())
            assertNotEquals(before, composeTestRule.numberFieldText(field), "pressing $key changes the amount")
            press("Delete last digit")
        }
    }

    private fun doneClosesTheKeypad() {
        press("Done entering amount")
        composeTestRule.onAllNodesWithTag(AMOUNT_KEYPAD_TAG).assertCountEquals(0)
    }

    private fun assertReachable(label: String) {
        val buttons = composeTestRule.onAllNodes(hasText(label) and hasClickAction())
        buttons[buttons.fetchSemanticsNodes().size - 1].assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = LANDSCAPE)
    fun aSheetKeypadInALandscapePhoneHasEveryKeyAndItsButton() {
        addAccount()
        everyKeyCanBePressed("Current balance")
        assertReachable("Add account")
    }

    @Test
    @Config(qualifiers = SMALL)
    fun aSheetKeypadInASmallWindowHasEveryKeyAndItsButton() {
        addAccount()
        everyKeyCanBePressed("Current balance")
        assertReachable("Add account")
    }

    @Test
    @Config(qualifiers = LANDSCAPE)
    fun aDialogKeypadInALandscapePhoneHasEveryKeyDoneAndSave() {
        updateBalance()
        everyKeyCanBePressed("New balance")
        assertReachable("Save")
        doneClosesTheKeypad()
    }

    @Test
    @Config(qualifiers = SMALL)
    fun aDialogKeypadInASmallWindowHasEveryKeyDoneAndSave() {
        updateBalance()
        everyKeyCanBePressed("New balance")
        assertReachable("Save")
        doneClosesTheKeypad()
    }
}
