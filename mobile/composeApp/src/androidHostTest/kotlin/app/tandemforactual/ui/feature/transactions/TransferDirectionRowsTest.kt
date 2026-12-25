package app.tandemforactual.ui.feature.transactions

import androidx.compose.foundation.layout.Column
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.tandemforactual.ui.core.TRANSFER
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.feature.transactions.components.TransferAccountRows
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** A transfer opened from either side shows the real direction; the stored account and payee stay as they are. */
@RunWith(RobolectricTestRunner::class)
class TransferDirectionRowsTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val state =
        AppState().apply {
            transactionType = TRANSFER
            selectedTransactionIsTransfer = true
            transactionAccount = "Joint checking"
            transactionPayee = "Rainy savings"
        }

    private var chosen = ""

    private fun show() {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                Column { TransferAccountRows(state, onChooseSource = { chosen = "account" }, onChooseDestination = { chosen = "payee" }) }
            }
        }
        composeTestRule.waitForIdle()
    }

    private fun top(text: String) = composeTestRule.onNodeWithText(text).getUnclippedBoundsInRoot().top

    @Test
    fun theSendingSideListsItsOwnAccountFirst() {
        state.selectedTransactionAmountMinor = -12_000L
        show()

        assertTrue(top("Joint checking") < top("Rainy savings"))
        composeTestRule.onNodeWithText("Joint checking").performClick()
        assertEquals("account", chosen)
    }

    @Test
    fun theReceivingSideListsTheOtherAccountAsFromAndItsOwnAsTo() {
        state.selectedTransactionAmountMinor = 12_000L
        show()

        assertTrue(top("Rainy savings") < top("Joint checking"))
        composeTestRule.onNodeWithText("Rainy savings").performClick()
        assertEquals("payee", chosen)
        composeTestRule.onNodeWithText("Joint checking").performClick()
        assertEquals("account", chosen)
    }

    @Test
    fun changingTheOwnAccountFromTheReceivingSideKeepsTheDirection() {
        state.selectedTransactionAmountMinor = 12_000L
        state.transactionAccount = "Everyday checking"
        show()

        assertTrue(top("Rainy savings") < top("Everyday checking"))
    }
}
