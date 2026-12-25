@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.accounts

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.ui.core.AMOUNT_KEYPAD_TAG
import app.tandemforactual.ui.core.format.DecimalSeparators
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.sheets.SheetCard
import app.tandemforactual.ui.design.templates.NumberKeypadSlot
import app.tandemforactual.ui.design.templates.ProvideNumberKeypad
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.numberFieldText
import app.tandemforactual.ui.pressNumber
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val LANDSCAPE = "en-rUS-w923dp-h411dp"
private const val SMALL = "en-rUS-w320dp-h470dp"
private const val TINY = "en-rUS-w320dp-h300dp"
private const val KEYS = "1234567890"

/** A keypad in the buttons of a sheet or dialog, in windows too short for header, keypad and buttons together, at text size 2.0. */
@RunWith(RobolectricTestRunner::class)
class FooterKeypadShortWindowTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val session = TandemMobileSession(TandemApiClient(), null, { 0L })

    private fun show(content: @Composable () -> Unit) {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) { content() }
        }
        composeTestRule.waitForIdle()
    }

    private fun addAccount() {
        val sheet =
            AddAccountSheetState(
                mutableStateOf(true),
                mutableStateOf(""),
                mutableStateOf(false),
                mutableStateOf(""),
                mutableStateOf(""),
                mutableStateOf(""),
            )
        show { AddAccountSheet(sheet, AppState(), session) }
    }

    private fun updateBalance() = show { AccountBalanceDialog(true, AppState(), 1_000L, false, onDismiss = {}, onSave = {}) }

    private fun press(description: String) =
        composeTestRule.onNode(hasContentDescription(description) and hasClickAction()).performScrollTo().performClick()

    private fun everyKeyCanBePressed(field: String) {
        composeTestRule.pressNumber(field, "1")
        val keypad = composeTestRule.onNodeWithTag(AMOUNT_KEYPAD_TAG).getUnclippedBoundsInRoot()
        assertTrue(keypad.height >= 48.dp, "the keypad keeps at least one key row, but is ${keypad.height}")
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
    @Config(qualifiers = LANDSCAPE, fontScale = 2f)
    fun aSheetKeypadInALandscapePhoneHasEveryKeyAndItsButton() {
        addAccount()
        everyKeyCanBePressed("Current balance")
        assertReachable("Add account")
    }

    @Test
    @Config(qualifiers = SMALL, fontScale = 2f)
    fun aSheetKeypadInASmallWindowHasEveryKeyAndItsButton() {
        addAccount()
        everyKeyCanBePressed("Current balance")
        assertReachable("Add account")
    }

    @Test
    @Config(qualifiers = LANDSCAPE, fontScale = 2f)
    fun aDialogKeypadInALandscapePhoneHasEveryKeyDoneAndSave() {
        updateBalance()
        everyKeyCanBePressed("New balance")
        assertReachable("Save")
        doneClosesTheKeypad()
    }

    @Test
    @Config(qualifiers = SMALL, fontScale = 2f)
    fun aDialogKeypadInASmallWindowHasEveryKeyDoneAndSave() {
        updateBalance()
        everyKeyCanBePressed("New balance")
        assertReachable("Save")
        doneClosesTheKeypad()
    }

    private fun assertReachableByScrolling(label: String) {
        val buttons = composeTestRule.onAllNodes(hasText(label) and hasClickAction())
        buttons[buttons.fetchSemanticsNodes().size - 1].performScrollTo().assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = TINY, fontScale = 2f)
    fun aSheetTooShortForTheButtonsAndOneKeyRowScrollsThemWithTheBody() {
        addAccount()
        everyKeyCanBePressed("Current balance")
        assertReachableByScrolling("Add account")
    }

    @Test
    @Config(qualifiers = TINY, fontScale = 2f)
    fun aDialogTooShortForTheButtonsAndOneKeyRowScrollsThemWithTheBody() {
        updateBalance()
        everyKeyCanBePressed("New balance")
        assertReachableByScrolling("Save")
        doneClosesTheKeypad()
    }

    private fun tallButtons(keypadSlot: Boolean) =
        @Composable {
            SheetCard(
                actions = {
                    if (keypadSlot) NumberKeypadSlot()
                    listOf("First button", "Second button").forEach {
                        Box(Modifier.fillMaxWidth().height(150.dp).clickable {}) { Text(it) }
                    }
                },
            ) { Text("Body") }
        }

    private fun buttonBounds() =
        listOf("First button", "Second button").map { composeTestRule.onNodeWithText(it).getUnclippedBoundsInRoot() }

    private fun assertButtonsUnchangedUnderAKeypadAbove(movesBeside: Boolean = false) {
        var wrapped by mutableStateOf(false)
        show {
            if (wrapped) {
                ProvideNumberKeypad(
                    DecimalSeparators('.', ','),
                ) { tallButtons(keypadSlot = false)() }
            } else {
                tallButtons(keypadSlot = false)()
            }
        }
        val before = buttonBounds()
        wrapped = true
        composeTestRule.waitForIdle()
        if (!movesBeside) assertEquals(before, buttonBounds())
        listOf("First button", "Second button").forEach { composeTestRule.onNodeWithText(it).assertIsDisplayed() }
        composeTestRule.onAllNodesWithTag(AMOUNT_KEYPAD_TAG).assertCountEquals(0)
    }

    @Test
    @Config(qualifiers = LANDSCAPE, fontScale = 2f)
    fun aSheetWithoutAKeypadIsTheSameUnderOneInALandscapePhone() = assertButtonsUnchangedUnderAKeypadAbove(movesBeside = true)

    @Test
    @Config(qualifiers = "en-rUS-w411dp-h923dp", fontScale = 2f)
    fun aSheetWithoutAKeypadIsTheSameUnderOneInANormalWindow() = assertButtonsUnchangedUnderAKeypadAbove()

    @Test
    @Config(qualifiers = LANDSCAPE, fontScale = 2f)
    fun aSheetWithAClosedKeypadShowsAllItsButtonsInALandscapePhone() {
        show { ProvideNumberKeypad(DecimalSeparators('.', ',')) { tallButtons(keypadSlot = true)() } }

        listOf("First button", "Second button").forEach { composeTestRule.onNodeWithText(it).assertIsDisplayed() }
        composeTestRule.onAllNodesWithTag(AMOUNT_KEYPAD_TAG).assertCountEquals(0)
    }
}
