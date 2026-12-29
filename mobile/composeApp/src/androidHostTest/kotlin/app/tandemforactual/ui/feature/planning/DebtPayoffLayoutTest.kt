package app.tandemforactual.ui.feature.planning

import androidx.compose.foundation.layout.Column
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import app.tandemforactual.data.planning.AccountKind
import app.tandemforactual.data.planning.DebtTerms
import app.tandemforactual.ui.core.format.formatCurrency
import app.tandemforactual.ui.core.planning.debtPayoffExtra
import app.tandemforactual.ui.core.planning.debtPayoffExtraSteps
import app.tandemforactual.ui.core.state.LiveAccountSummary
import app.tandemforactual.ui.core.ui.DebtTermsSheet
import app.tandemforactual.ui.design.inputs.WrappingFilterPills
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w320dp-h800dp")
class DebtPayoffLayoutTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val card = LiveAccountSummary("card", "Rewards credit card", -270_040, AccountKind.CREDIT_CARD, false)
    private val loan = LiveAccountSummary("loan", "Car loan", -1_084_995, AccountKind.LOAN, false)
    private val paidCard = LiveAccountSummary("paid", "Store card", -5_000, AccountKind.CREDIT_CARD, false)

    @Test
    fun extraStartsAtNoneUntilOneIsChosen() {
        val steps = debtPayoffExtraSteps(7_500)

        assertEquals(0L, debtPayoffExtra(null, steps))
        assertEquals(steps[3], debtPayoffExtra(steps[3], steps))
        assertEquals(0L, debtPayoffExtra(123L, steps))
    }

    @Test
    fun debtsMissingAnAprOrMinimumAreCountedAsLeftOut() {
        val terms =
            mapOf(
                "card" to DebtTerms("t1", "card", 1_999, 7_500),
                "loan" to DebtTerms("t2", "loan", aprBasisPoints = 650),
                "paid" to DebtTerms("t3", "paid", paysInFull = true),
            )
        val termsFor = { account: LiveAccountSummary -> terms[account.id] }

        assertEquals(1, debtsWithoutDetails(listOf(card, loan, paidCard), termsFor))
        assertEquals(2, debtsWithoutDetails(listOf(card, loan, loan.copy(id = "other")), termsFor))
        assertEquals(0, debtsWithoutDetails(listOf(card, paidCard), termsFor))
    }

    @Test
    fun theLeftOutLineUsesPlurals() {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                Column {
                    DebtsNotCounted(1)
                    DebtsNotCounted(2)
                    DebtsNotCounted(0)
                }
            }
        }

        composeTestRule.onNodeWithText("Not counting 1 debt without details").assertExists()
        composeTestRule.onNodeWithText("Not counting 2 debts without details").assertExists()
        composeTestRule.onNodeWithText("Not counting 0 debts without details").assertDoesNotExist()
    }

    @Test
    fun extraChipsWrapSoEveryAmountShowsWhole() {
        val steps = debtPayoffExtraSteps(7_500)
        var picked: Long? = null
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                WrappingFilterPills(
                    steps.map { it to if (it == 0L) "None" else "+${formatCurrency(it)}" },
                    debtPayoffExtra(picked, steps),
                    { picked = it },
                    amountLabels = true,
                )
            }
        }

        composeTestRule.onNodeWithText("None").assertIsSelected()
        val right =
            composeTestRule
                .onRoot()
                .fetchSemanticsNode()
                .boundsInRoot.right
        steps.drop(1).forEach { assertEndsBy("+${formatCurrency(it)}", right) }
        composeTestRule.onNodeWithText("+${formatCurrency(steps.last())}").performClick()
        assertEquals(steps.last(), picked)
    }

    @Test
    fun debtDetailsWrapTheirChoicesAndShowNoExampleValues() {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                DebtTermsSheet(card, null, null, emptyList(), onSave = {}, onDismiss = {})
            }
        }

        val right =
            composeTestRule
                .onNodeWithText("Save")
                .fetchSemanticsNode()
                .boundsInRoot.right
        assertEndsBy("I carry a balance", right)
        assertEndsBy("I pay it in full each month", right)
        listOf("19.99", "12", "24", "0").forEach { composeTestRule.onNodeWithText(it).assertDoesNotExist() }
    }

    private fun assertEndsBy(
        text: String,
        right: Float,
    ) {
        val node = composeTestRule.onNodeWithText(text).fetchSemanticsNode()
        val end = node.positionInRoot.x + node.size.width
        assertTrue(node.positionInRoot.x >= 0f && end <= right, "$text runs past the edge: ends at $end, edge at $right")
    }
}
