package app.tandemforactual.ui.feature.accounts

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.unit.dp
import app.tandemforactual.data.planning.AccountKind
import app.tandemforactual.ui.design.templates.FocusOnOpen
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemIconSize
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.accounts_close_message
import app.tandemforactual.ui.generated.resources.accounts_close_message_delete
import app.tandemforactual.ui.generated.resources.accounts_close_message_keep
import app.tandemforactual.ui.generated.resources.accounts_closed_label
import app.tandemforactual.ui.generated.resources.bank_off_budget
import app.tandemforactual.ui.generated.resources.bank_on_budget
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AccountScreensWordingTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun closingAnEmptyAccountSaysItIsDeletedAndOnlyALinkedOneMentionsItsBank() {
        assertEquals(Res.string.accounts_close_message_delete, closeAccountMessage(0L, bankLinked = true))
        assertEquals(Res.string.accounts_close_message_delete, closeAccountMessage(0L, bankLinked = false))
        assertEquals(Res.string.accounts_close_message, closeAccountMessage(4L, bankLinked = true))
        assertEquals(Res.string.accounts_close_message_keep, closeAccountMessage(4L, bankLinked = false))
        assertEquals(Res.string.accounts_close_message_keep, closeAccountMessage(null, bankLinked = false))
    }

    @Test
    fun aClosedAccountIsBadgedClosed() {
        assertEquals(Res.string.accounts_closed_label, accountStatusLabel(closed = true, offBudget = true))
        assertEquals(Res.string.bank_off_budget, accountStatusLabel(closed = false, offBudget = true))
        assertEquals(Res.string.bank_on_budget, accountStatusLabel(closed = false, offBudget = false))
    }

    @Test
    fun aBlankStartingBalanceIsZeroAndAnUnreadableOneBlocksAdding() {
        assertEquals(0L, startingBalanceMinor("  "))
        assertEquals(-250_050L, startingBalanceMinor("-2500.5"))
        assertNull(startingBalanceMinor("twelve"))
    }

    @Test
    fun aClosedAccountShowsNoQuickActions() {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                Column {
                    AccountQuickActions(
                        accountOpen = false,
                        addEnabled = false,
                        reconcileEnabled = false,
                        importEnabled = false,
                        onAdd = {},
                        onReconcile = {},
                        onImport = {},
                        onUpdateBalance = {},
                    )
                }
            }
        }

        composeTestRule.onAllNodesWithText("Add").assertCountEquals(0)
        composeTestRule.onAllNodesWithText("Reconcile").assertCountEquals(0)
    }

    @Test
    fun aPickerRowShowsItsChoiceWithAChevronOnlyWhenItOpens() {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                Column(Modifier.width(360.dp)) {
                    AccountKindPicker(AccountKind.BANK, suggested = false, enabled = true) {}
                    AccountKindPicker(AccountKind.BANK, suggested = false, enabled = false) {}
                }
            }
        }

        val choices = composeTestRule.onAllNodesWithText("Bank account", useUnmergedTree = true)
        choices.assertCountEquals(2)
        val opens = choices[0].getUnclippedBoundsInRoot()
        val fixed = choices[1].getUnclippedBoundsInRoot()
        assertTrue(fixed.right - opens.right >= TandemIconSize.medium, "no chevron beside the choice: ${opens.right} vs ${fixed.right}")
    }

    @Test
    fun retirementAndCryptoAccountsShowTheirTypes() {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                Column(Modifier.width(360.dp)) {
                    AccountKindPicker(AccountKind.RETIREMENT, suggested = true, enabled = true) {}
                    AccountKindPicker(AccountKind.CRYPTO, suggested = true, enabled = true) {}
                }
            }
        }

        composeTestRule.onAllNodesWithText("Retirement", useUnmergedTree = true).assertCountEquals(1)
        composeTestRule.onAllNodesWithText("Crypto", useUnmergedTree = true).assertCountEquals(1)
    }

    @Test
    fun aFieldOpenedForTypingTakesFocusOnceItsSheetSettles() {
        composeTestRule.mainClock.autoAdvance = false
        composeTestRule.setContent {
            val focus = remember { FocusRequester() }
            FocusOnOpen(focus, SETTLE_MILLIS, enabled = true, key = Unit)
            BasicTextField(rememberTextFieldState(), Modifier.focusRequester(focus).semantics { contentDescription = "Name" })
        }
        composeTestRule.mainClock.advanceTimeByFrame()
        composeTestRule.onNodeWithContentDescription("Name").assertIsNotFocused()
        composeTestRule.mainClock.advanceTimeBy(SETTLE_MILLIS + 200)
        composeTestRule.onNodeWithContentDescription("Name").assertIsFocused()
    }

    private companion object {
        const val SETTLE_MILLIS = 360L
    }
}
