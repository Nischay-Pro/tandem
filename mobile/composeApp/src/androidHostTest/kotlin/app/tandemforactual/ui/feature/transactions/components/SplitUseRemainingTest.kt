package app.tandemforactual.ui.feature.transactions.components

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import app.tandemforactual.data.store.BudgetDisplaySettings
import app.tandemforactual.ui.WithNumberKeypad
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.SplitLine
import app.tandemforactual.ui.core.state.TransactionSplitDraft
import app.tandemforactual.ui.core.state.formatAmount
import app.tandemforactual.ui.core.state.formatCurrency
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.pressNumber
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SplitUseRemainingTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val yen = BudgetDisplaySettings("JPY", "¥", 0, "comma-dot", false, null, false)

    private fun state(
        vararg parts: String,
        settings: BudgetDisplaySettings? = null,
    ) = AppState().apply {
        budgetDisplaySettings = settings
        transactionSplit =
            TransactionSplitDraft(parts.mapIndexed { index, text -> SplitLine(index + 1, text, "c$index", "Part ${index + 1}") })
    }

    private fun show(
        state: AppState,
        total: Long,
    ) {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                WithNumberKeypad(state.budgetDisplaySettings) {
                    TransactionSplitCard(state, navigation, totalMinor = total, onDismissKeypad = {})
                }
            }
        }
    }

    private val navigation =
        AppNavigation(open = {}, reset = {}, replaceTop = {}, newTransaction = {}, selectTab = {}, back = {}, backToList = {})

    private fun useRemaining(
        part: Int,
        label: String? = null,
    ) {
        composeTestRule.pressNumber("Amount for Part $part", "")
        composeTestRule.onNodeWithText(label ?: "Use remaining", substring = label == null).performScrollTo().performClick()
        composeTestRule.waitForIdle()
    }

    private fun amounts(state: AppState) = state.transactionSplit?.lines?.map { it.amountText }

    @Test
    fun aPartTakesWhatIsLeftOnTopOfItself() {
        val state = state("30.00")
        show(state, 5_000)
        useRemaining(1, "Use remaining: ${state.formatCurrency(2_000)}")
        assertEquals(listOf(state.formatAmount(5_000)), amounts(state))
        composeTestRule.onNodeWithText("Every part is assigned").assertExists()
    }

    @Test
    fun aPartOverTheTotalGivesBackWhatIsOver() {
        val state = state("50.00", "8.50")
        show(state, 5_000)
        useRemaining(2, "Use remaining: ${state.formatCurrency(-850)}")
        assertEquals(listOf(state.formatAmount(5_000), state.formatAmount(0)), amounts(state))
    }

    @Test
    fun anEmptyPartTakesTheLeftover() {
        val state = state("30.00", "")
        show(state, 5_000)
        useRemaining(2)
        assertEquals(listOf(state.formatAmount(3_000), state.formatAmount(2_000)), amounts(state))
    }

    @Test
    fun negativePartsAddUpWithTheirSign() {
        val state = state("-10.00", "")
        show(state, 5_000)
        useRemaining(2, "Use remaining: ${state.formatCurrency(6_000)}")
        assertEquals(listOf(state.formatAmount(-1_000), state.formatAmount(6_000)), amounts(state))
    }

    @Test
    fun aNegativePartCanTakeTheLeftoverToo() {
        val state = state("-10.00", "")
        show(state, 5_000)
        useRemaining(1, "Use remaining: ${state.formatCurrency(6_000)}")
        assertEquals(listOf(state.formatAmount(5_000), ""), amounts(state))
    }

    @Test
    fun threePartsShareTheLeftoverWithTheFocusedOne() {
        val state = state("10.00", "20.00", "")
        show(state, 5_000)
        useRemaining(1, "Use remaining: ${state.formatCurrency(2_000)}")
        assertEquals(listOf(state.formatAmount(3_000), state.formatAmount(2_000), ""), amounts(state))
    }

    @Test
    fun wholeYenAreAddedWithoutDecimals() {
        val state = state("1,000", "", settings = yen)
        show(state, 150_000)
        useRemaining(2)
        assertEquals(listOf("1,000", "500"), amounts(state))
    }

    @Test
    fun nothingLeftHidesTheButton() {
        val state = state("20.00", "30.00")
        show(state, 5_000)
        composeTestRule.pressNumber("Amount for Part 2", "")
        composeTestRule.onNodeWithText("Use remaining", substring = true).assertDoesNotExist()
    }

    @Test
    fun aPartStillBeingTypedIsReadBeforeTheLeftoverIsAdded() {
        val state = state("", "10.00")
        show(state, 5_000)
        composeTestRule.pressNumber("Amount for Part 1", "15.")
        composeTestRule.onNodeWithText("Use remaining", substring = true).performSemanticsAction(SemanticsActions.OnClick)
        composeTestRule.waitForIdle()
        assertEquals(listOf(state.formatAmount(4_000), state.formatAmount(1_000)), amounts(state))
    }

    @Test
    fun hiddenAmountsStayOutOfTheButtonTheStatusAndTheirSpokenText() {
        val state = state("30.00").apply { privacyModeEnabled = true }
        show(state, 5_000)
        composeTestRule.pressNumber("Amount for Part 1", "")
        composeTestRule.onNodeWithText("Some left to assign").assertExists()
        val shownLeftover = hasText("20.00", substring = true) or hasContentDescription("20.00", substring = true)
        assertTrue(composeTestRule.onAllNodes(shownLeftover).fetchSemanticsNodes().isEmpty())
        composeTestRule.onNodeWithText("Use remaining").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        assertEquals(listOf(state.formatAmount(5_000)), amounts(state))
    }

    @Test
    fun hiddenAmountsMaskAnOverAssignedSplit() {
        val state = state("60.00").apply { privacyModeEnabled = true }
        show(state, 5_000)
        composeTestRule.onNodeWithText("More than the total").assertExists()
        val shownOver = hasText("10.00", substring = true) or hasContentDescription("10.00", substring = true)
        assertTrue(composeTestRule.onAllNodes(shownOver).fetchSemanticsNodes().isEmpty())
    }
}
