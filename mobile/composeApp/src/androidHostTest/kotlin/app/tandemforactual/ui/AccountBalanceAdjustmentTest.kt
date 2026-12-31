package app.tandemforactual.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.feature.accounts.AccountBalanceDialog
import app.tandemforactual.ui.feature.accounts.CreditBalanceHint
import app.tandemforactual.ui.feature.accounts.balanceAdjustmentMinor
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

private const val IN_CREDIT = "Saves as money in credit. Tap ± if you owe it."

@RunWith(RobolectricTestRunner::class)
class AccountBalanceAdjustmentTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun addsTheDifferenceBetweenTheBalanceAndTheNewOne() {
        assertEquals(-150_000L, balanceAdjustmentMinor(2_000_000, 1_850_000))
        assertEquals(25_000L, balanceAdjustmentMinor(-25_000, 0))
        assertEquals(-5_000L, balanceAdjustmentMinor(-1_200_000, -1_205_000))
        assertNull(balanceAdjustmentMinor(42, 42))
    }

    @Test
    fun aLoanBalanceWithoutAMinusSaysItIsMoneyInCredit() {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                AccountBalanceDialog(true, AppState(), 840_000, owesMoney = true, saving = false, onDismiss = {}) {}
            }
        }

        composeTestRule.onNodeWithText(IN_CREDIT).assertExists()
    }

    @Test
    fun onlyMoneyInCreditOnADebtAccountIsPointedOut() {
        var owes by mutableStateOf(true)
        var balance by mutableStateOf<Long?>(-840_000)
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                CreditBalanceHint(owes, balance)
            }
        }

        composeTestRule.onNodeWithText(IN_CREDIT).assertDoesNotExist()
        balance = null
        composeTestRule.onNodeWithText(IN_CREDIT).assertDoesNotExist()
        balance = 840_000
        composeTestRule.onNodeWithText(IN_CREDIT).assertExists()
        owes = false
        composeTestRule.onNodeWithText(IN_CREDIT).assertDoesNotExist()
    }
}
