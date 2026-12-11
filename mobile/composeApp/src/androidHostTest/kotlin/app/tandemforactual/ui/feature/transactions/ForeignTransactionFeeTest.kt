package app.tandemforactual.ui.feature.transactions

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.pressKey
import app.tandemforactual.api.client.ExchangeRateDay
import app.tandemforactual.api.client.ExchangeRateException
import app.tandemforactual.api.client.ExchangeRateSource
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.planning.ForeignFeeSplit
import app.tandemforactual.data.planning.ForeignTransactionFee
import app.tandemforactual.data.store.BudgetDisplaySettings
import app.tandemforactual.ui.app.routes.CategoryPickerModel
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.planning.LocalExchangeRateSource
import app.tandemforactual.ui.core.session.planning.saveForeignTransactionFee
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveCategoryGroupSummary
import app.tandemforactual.ui.core.state.LiveCategorySummary
import app.tandemforactual.ui.core.state.SplitLine
import app.tandemforactual.ui.core.state.formatAmount
import app.tandemforactual.ui.design.templates.AMOUNT_KEYPAD_TAG
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.feature.transactions.components.NewTransactionForm
import app.tandemforactual.ui.feature.transactions.components.TransactionFormPickerState
import app.tandemforactual.ui.newPlanningTestDatabase
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
class ForeignTransactionFeeTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val database = newPlanningTestDatabase()
    private val session = TandemMobileSession(TandemApiClient(), database, { 1_000L })
    private val observing = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val saves = mutableListOf<Boolean>()
    private val focusedRate = hasContentDescription("1 EUR in USD") and isFocused()
    private val state =
        AppState().apply {
            selectedBudgetId = BUDGET
            budgetDisplaySettings = USD
            transactionAmount = formatAmount(0)
            newTransactionAccountId = "checking"
            transactionAccount = "Visa"
            transactionCategory = "Groceries"
            newTransactionCategoryId = "groceries"
            transactionDate = "2026-11-02"
            transactionNotes = "Dinner"
        }

    @After
    fun close() {
        observing.cancel()
        database.close()
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp")
    fun theFirstFeeAsksAndRemembersAnOwnLineInTheFeeCategory() {
        enterEuros(card(ForeignFeeSplit.UNSET, "fees"))

        assertEquals("47.28", state.transactionAmount)
        assertEquals("Dinner [FX EUR 42.50 @ 1.08 USD + 1.38 Foreign transaction fee · 3%]", state.transactionNotes)
        composeTestRule.onNodeWithContentDescription("Foreign transaction fee in USD").performScrollTo()
        composeTestRule.onNodeWithText("Not chosen for this card yet. Tandem asks when you save.").assertExists()

        composeTestRule.onNodeWithContentDescription("Save transaction").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Record the foreign transaction fee as its own line or include it in the amount?").assertExists()
        composeTestRule.onNodeWithText("Remember for this card").assertIsOn()
        assertEquals(emptyList(), saves)

        composeTestRule.onNodeWithText("Record it as its own line").performClick()
        composeTestRule.waitForIdle()

        assertEquals(listOf(false), saves)
        assertEquals(
            listOf(SplitLine(1, "45.90", "groceries", "Groceries"), SplitLine(2, "1.38", "fees", "Bank fees")),
            state.transactionSplit?.lines,
        )
        composeTestRule.waitUntil(5_000) { session.planning.foreignTransactionFees["checking"]?.split == ForeignFeeSplit.SEPARATE }
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp")
    fun withoutRememberingTheFeeStaysInTheAmountAndTheQuestionComesBack() {
        enterEuros(card(ForeignFeeSplit.UNSET, "fees"))

        composeTestRule.onNodeWithContentDescription("Save transaction").performClick()
        composeTestRule.onNodeWithText("Remember for this card").performClick().assertIsOff()
        composeTestRule.onNodeWithText("Include it in the amount").performClick()
        composeTestRule.waitForIdle()

        assertEquals(listOf(false), saves)
        assertNull(state.transactionSplit)
        assertEquals("47.28", state.transactionAmount)
        assertEquals(ForeignFeeSplit.UNSET, session.planning.foreignTransactionFees["checking"]?.split)

        composeTestRule.runOnIdle { state.transactionsAddedInARow += 1 }
        composeTestRule.onNodeWithContentDescription("Save transaction").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Record the foreign transaction fee as its own line or include it in the amount?").assertExists()
        composeTestRule.onNodeWithText("Remember for this card").assertIsOn()
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp")
    fun theToggleKeepsOneTransactionsFeeInTheAmount() {
        enterEuros(card(ForeignFeeSplit.SEPARATE, "fees"))

        composeTestRule
            .onNodeWithText("Record the fee as its own line")
            .performScrollTo()
            .assertIsOn()
            .performClick()
            .assertIsOff()
        composeTestRule.onNodeWithText("For this transaction, the fee is part of the amount.").assertExists()
        composeTestRule.onNodeWithContentDescription("Fee label").performScrollTo().performTextReplacement("Bank charge abroad")
        composeTestRule.waitForIdle()
        assertEquals("Dinner [FX EUR 42.50 @ 1.08 USD + 1.38 Bank charge abroad]", state.transactionNotes)

        composeTestRule.onNodeWithContentDescription("Save transaction").performClick()
        composeTestRule.waitForIdle()

        assertEquals(listOf(false), saves)
        assertNull(state.transactionSplit)
        composeTestRule
            .onNodeWithText(
                "Record the foreign transaction fee as its own line or include it in the amount?",
            ).assertDoesNotExist()
        assertEquals(ForeignFeeSplit.SEPARATE, session.planning.foreignTransactionFees["checking"]?.split)
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp")
    fun anOwnLineWithoutACategoryAsksForOneAndKeepsItForTheCard() {
        enterEuros(card(ForeignFeeSplit.SEPARATE, null))

        composeTestRule.onNodeWithContentDescription("Save transaction").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Category for foreign transaction fees").assertExists()
        assertEquals(emptyList(), saves)

        composeTestRule.onNodeWithText("Bank fees").performClick()
        composeTestRule.waitForIdle()

        assertEquals(listOf(false), saves)
        assertEquals(listOf("groceries", "fees"), state.transactionSplit?.lines?.map { it.categoryId })
        assertEquals(listOf("45.90", "1.38"), state.transactionSplit?.lines?.map { it.amountText })
        composeTestRule.waitUntil(5_000) { session.planning.foreignTransactionFees["checking"]?.categoryId == "fees" }
    }

    private fun card(
        split: ForeignFeeSplit,
        categoryId: String?,
    ) = ForeignTransactionFee("checking", 300, 0L, split, categoryId)

    /** Saves [fee] for the card, opens a new transaction and types €42.50 at 1.08 dollars each. */
    private fun enterEuros(fee: ForeignTransactionFee) {
        with(session.planning) { observing.observe(BUDGET) }
        runBlocking { session.planning.saveForeignTransactionFee(BUDGET, fee) }
        composeTestRule.waitUntil(5_000) { session.planning.foreignTransactionFees["checking"] == fee }
        val categories =
            CategoryPickerModel(
                listOf(LiveCategoryGroupSummary("bills", "Bills", listOf(LiveCategorySummary("fees", "Bank fees", 0, 0, 0)))),
                emptyList(),
                emptyList(),
                emptyList(),
            )
        val navigation =
            AppNavigation(open = {}, reset = {}, replaceTop = {}, newTransaction = {}, selectTab = {}, back = {}, backToList = {})
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                CompositionLocalProvider(LocalExchangeRateSource provides { NoRates }) {
                    NewTransactionForm(
                        state,
                        navigation,
                        session,
                        emptyList(),
                        TransactionFormPickerState(),
                        receiptCategories = { categories },
                        onCreateTransaction = { _, addAnother -> saves += addAnother },
                    )
                }
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag(AMOUNT_KEYPAD_TAG).performKeyInput {
            listOf(Key.Four, Key.Two, Key.Period, Key.Five).forEach { pressKey(it) }
        }
        composeTestRule.onNodeWithContentDescription("Amount in USD. Change the currency").performClick()
        composeTestRule.onNodeWithContentDescription("Search currencies").performTextReplacement("EUR")
        composeTestRule.onNodeWithText("EUR · ", substring = true).performClick()
        composeTestRule.waitUntil(5_000) { composeTestRule.onAllNodes(focusedRate).fetchSemanticsNodes().isNotEmpty() }
        composeTestRule.onNode(focusedRate).performTextReplacement("1.08")
        composeTestRule.onNodeWithText("Use this rate").performClick()
        composeTestRule.waitForIdle()
    }

    private object NoRates : ExchangeRateSource {
        override suspend fun latest(
            base: String,
            symbols: Set<String>,
        ): ExchangeRateDay = throw ExchangeRateException.BadResponse()

        override suspend fun range(
            base: String,
            symbols: Set<String>,
            from: String,
            to: String,
        ): List<ExchangeRateDay> = throw ExchangeRateException.BadResponse()
    }

    private companion object {
        const val BUDGET = "budget-1"
        val USD =
            BudgetDisplaySettings(
                currencyCode = "USD",
                currencySymbol = "$",
                currencyFractionDigits = 2,
                numberFormat = "comma-dot",
                hideFraction = false,
                currencySymbolPosition = "before",
                currencySpaceBetweenAmountAndSymbol = false,
            )
    }
}
