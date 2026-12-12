package app.tandemforactual.ui.feature.accounts

import androidx.compose.foundation.layout.Column
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import kotlin.test.Test
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AccountDetailHeaderTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private fun showHeader(converted: String?) {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                Column {
                    AccountDetailHeader(
                        accountName = "Everyday checking",
                        description = "On budget",
                        balance = "$1,250.00",
                        converted = converted,
                        account = null,
                        editEnabled = true,
                        onEdit = {},
                    )
                }
            }
        }
    }

    @Test
    fun foreignAccountShowsOnlyTheConvertedBalanceUnderTheHero() {
        showHeader("≈ €1,150.00")

        composeTestRule.onNodeWithText("≈ €1,150.00").assertIsDisplayed()
        composeTestRule.onAllNodesWithText("Everyday checking", substring = true).assertCountEquals(0)
    }

    @Test
    fun accountInTheBudgetCurrencyHasNoSubtitle() {
        showHeader(null)

        composeTestRule.onAllNodesWithText(" · ", substring = true).assertCountEquals(0)
        composeTestRule.onAllNodesWithText("Everyday checking", substring = true).assertCountEquals(0)
    }
}
