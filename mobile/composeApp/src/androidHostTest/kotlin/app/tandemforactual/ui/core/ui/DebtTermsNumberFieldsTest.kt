package app.tandemforactual.ui.core.ui

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.tandemforactual.data.planning.AccountKind
import app.tandemforactual.data.planning.DebtTerms
import app.tandemforactual.ui.core.state.LiveAccountSummary
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.numberFieldText
import app.tandemforactual.ui.pressNumber
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w320dp-h800dp")
class DebtTermsNumberFieldsTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val loan = LiveAccountSummary("loan", "Car loan", -1_084_995, AccountKind.LOAN, false)

    @Test
    fun debtTermsKeepTheirDecimalsWhenSavedAndOpenedAgain() {
        var saved: DebtTerms? = null
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                DebtTermsSheet(loan, saved, null, emptyList(), onSave = { saved = it }, onDismiss = {})
            }
        }

        composeTestRule.pressNumber("APR (%)", "5.25")
        composeTestRule.pressNumber("Minimum payment", "250.75")
        composeTestRule.pressNumber("Due day of the month", "9")
        composeTestRule.onNodeWithText("Save").performClick()

        composeTestRule.runOnIdle {
            assertEquals(525, saved?.aprBasisPoints)
            assertEquals(25_075L, saved?.minimumPaymentMinor)
            assertEquals(9, saved?.dueDay)
        }
    }

    @Test
    fun savedTermsOpenWithTheSameFigures() {
        val terms = DebtTerms("t", "loan", aprBasisPoints = 525, minimumPaymentMinor = 25_075, dueDay = 9)
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                DebtTermsSheet(loan, terms, null, emptyList(), onSave = {}, onDismiss = {})
            }
        }

        assertEquals("APR (%) (optional): 5.25 %", composeTestRule.numberFieldText("APR (%)"))
        assertEquals("Minimum payment (optional): 250.75", composeTestRule.numberFieldText("Minimum payment"))
    }

    @Test
    fun emptyTermsShowGrayHintsAndMarkEveryFieldOptional() {
        val card = LiveAccountSummary("card", "Visa", -1_000, AccountKind.CREDIT_CARD, false)
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                DebtTermsSheet(card, null, null, emptyList(), onSave = {}, onDismiss = {})
            }
        }

        mapOf(
            "APR (%)" to "0",
            "Minimum payment" to "0.00",
            "Due day of the month" to "1 to 31",
            "Statement closes on day" to "1 to 31",
            "Credit limit" to "0.00",
        ).forEach { (label, hint) ->
            assertEquals("$label (optional): Empty ($hint)", composeTestRule.numberFieldText(label))
        }
        composeTestRule.onAllNodesWithText("0.00", useUnmergedTree = true).assertCountEquals(2)
        composeTestRule.onAllNodesWithText("1 to 31", useUnmergedTree = true).assertCountEquals(2)
    }
}
