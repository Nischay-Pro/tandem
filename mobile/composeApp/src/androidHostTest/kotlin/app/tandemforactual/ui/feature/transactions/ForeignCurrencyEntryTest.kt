@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.transactions

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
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
import app.tandemforactual.data.planning.ExchangeRate
import app.tandemforactual.data.store.BudgetDisplaySettings
import app.tandemforactual.ui.BUDGET
import app.tandemforactual.ui.TestDatabases
import app.tandemforactual.ui.USD
import app.tandemforactual.ui.app.routes.CategoryPickerModel
import app.tandemforactual.ui.core.AMOUNT_KEYPAD_TAG
import app.tandemforactual.ui.core.platform.DeviceConnectivity
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.planning.ExchangeRateFetching
import app.tandemforactual.ui.core.session.planning.LocalExchangeRateSource
import app.tandemforactual.ui.core.session.planning.useRecentCurrency
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.formatAmount
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.feature.transactions.components.AmountCurrencyChip
import app.tandemforactual.ui.feature.transactions.components.EditTransactionForm
import app.tandemforactual.ui.feature.transactions.components.ForeignAmountEntry
import app.tandemforactual.ui.feature.transactions.components.ForeignAmountForm
import app.tandemforactual.ui.feature.transactions.components.ForeignRateSource
import app.tandemforactual.ui.feature.transactions.components.NewTransactionForm
import app.tandemforactual.ui.feature.transactions.components.RateLookup
import app.tandemforactual.ui.feature.transactions.components.RateLookupContext
import app.tandemforactual.ui.feature.transactions.components.RateOrigin
import app.tandemforactual.ui.feature.transactions.components.TransactionAmountEntryState
import app.tandemforactual.ui.feature.transactions.components.TransactionCurrency
import app.tandemforactual.ui.feature.transactions.components.TransactionFormPickerState
import app.tandemforactual.ui.feature.transactions.components.amountTarget
import app.tandemforactual.ui.feature.transactions.components.choose
import app.tandemforactual.ui.feature.transactions.components.findRate
import app.tandemforactual.ui.feature.transactions.components.keypadActions
import app.tandemforactual.ui.feature.transactions.components.transactionCurrency
import app.tandemforactual.ui.feature.transactions.components.typeRate
import app.tandemforactual.ui.feature.transactions.components.useRate
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
class ForeignCurrencyEntryTest {
    @get:Rule(order = 0)
    val databases = TestDatabases()

    @get:Rule(order = 1)
    val composeTestRule = createComposeRule()

    private val focusedRate = hasContentDescription("1 EUR in USD") and isFocused()

    @After
    fun forgetConnectivity() = DeviceConnectivity.report(null)

    @Test
    @Config(qualifiers = "w411dp-h891dp")
    fun withFetchingOnTheRateForTheTransactionDayConvertsTheAmount() {
        DeviceConnectivity.report(true)
        val source = RecordingSource(history = listOf(ExchangeRateDay("2026-10-30", "EUR", mapOf("USD" to "1.0800"))))
        val state = newTransaction().apply { exchangeRateFetching = ExchangeRateFetching(enabled = true) }
        showNewTransaction(state, source)

        typeOnKeypad(listOf(Key.Four, Key.Two, Key.Period, Key.Five))
        chooseCurrency("USD", "EUR")
        composeTestRule.waitUntil(5_000) { state.transactionAmount == "45.90" }

        assertEquals(listOf("range EUR [USD] 2026-10-26 2026-11-02"), source.calls)
        assertEquals("Dinner [FX EUR 42.50 @ 1.08 USD]", state.transactionNotes)
        composeTestRule.onNodeWithText("42.50").assertExists()
        composeTestRule.onNodeWithContentDescription("1 EUR in USD").assertTextContains("1.08")
        composeTestRule.onNodeWithText("Market rate · ", substring = true).assertExists()
        composeTestRule.onNodeWithText("mid-market", substring = true).assertDoesNotExist()
        composeTestRule.onNodeWithContentDescription("About this rate").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("mid-market", substring = true).assertExists()

        composeTestRule.onNodeWithContentDescription("Charged in USD").performScrollTo().performTextReplacement("46.00")
        composeTestRule.waitForIdle()

        assertEquals("46.00", state.transactionAmount)
        assertEquals("Dinner [FX EUR 42.50 @ 1.082352941 USD]", state.transactionNotes)
        composeTestRule.onNodeWithText("Your rate").assertExists()
        composeTestRule.onNodeWithText("Market rate · ", substring = true).assertDoesNotExist()

        composeTestRule.onNodeWithText("Use market rate").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        assertEquals("45.90", state.transactionAmount)
        assertEquals("Dinner [FX EUR 42.50 @ 1.08 USD]", state.transactionNotes)
        composeTestRule.onNodeWithText("Market rate · ", substring = true).assertExists()
        composeTestRule.onNodeWithText("Your rate").assertDoesNotExist()
        assertEquals(1, source.calls.size)
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp")
    fun aSavedRateIsLabelledAndCanBeRestoredAfterTypingAnother() {
        val state = newTransaction()
        val account = TransactionCurrency("USD", 2)
        val entry = ForeignAmountEntry(currency = "EUR", amountMinor = 1_000L)
        entry.useRate("1.25", RateOrigin.SAVED, "EUR>USD@2026-11-02", "2026-10-31")
        val form = ForeignAmountForm(entry, account, TransactionAmountEntryState(keypadVisible = false))
        composeTestRule.setContent { Themed(RecordingSource()) { ForeignRateSource(state, form) } }

        composeTestRule.onNodeWithText("Saved rate · ", substring = true).assertExists()
        composeTestRule.onNodeWithContentDescription("About this rate").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("the rate you saved in Tandem", substring = true).assertExists()

        composeTestRule.runOnIdle { entry.typeRate("1.3", state, account) }
        composeTestRule.onNodeWithText("Your rate").assertExists()
        assertEquals("13.00", state.transactionAmount)

        composeTestRule.onNodeWithText("Use saved rate").performClick()
        composeTestRule.waitForIdle()

        assertEquals("1.25", entry.rateText)
        assertEquals("12.50", state.transactionAmount)
        assertEquals("Dinner [FX EUR 10.00 @ 1.25 USD]", state.transactionNotes)
        composeTestRule.onNodeWithText("Saved rate · ", substring = true).assertExists()
    }

    @Test
    fun aBudgetWithoutACurrencyNamesNoneUntilOneIsChosen() {
        val session = TandemMobileSession(TandemApiClient(), databases.open(), { 1_000L })
        val none = AppState().apply { budgetDisplaySettings = BudgetDisplaySettings("", "", 2, "comma-dot", false, null, false) }
        assertFalse(session.transactionCurrency(none).named)
        assertTrue(session.transactionCurrency(AppState()).named)
        val entry = ForeignAmountEntry()
        val account = TransactionCurrency("USD", 2, named = false)
        val form = ForeignAmountForm(entry, account, TransactionAmountEntryState(keypadVisible = false))
        composeTestRule.setContent { Themed(RecordingSource()) { AmountCurrencyChip(form) {} } }

        composeTestRule.onNodeWithText("Currency").assertExists()
        composeTestRule.onNodeWithText("USD").assertDoesNotExist()
        composeTestRule.onNodeWithContentDescription("Budget without a currency. Choose this amount’s currency").performClick()
        assertTrue(entry.pickerOpen)

        composeTestRule.runOnIdle { entry.choose("EUR", none, account) }
        composeTestRule.onNodeWithText("EUR").assertExists()

        composeTestRule.runOnIdle { entry.choose("USD", none, account) }
        composeTestRule.onNodeWithText("USD").assertExists()
        assertNull(form.foreign)
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp")
    fun thePickerSearchesByCodeNameAndCountryAndListsTheAccountCurrencyThenRecentOnes() {
        val session = TandemMobileSession(TandemApiClient(), databases.open(), { 1_000L })
        val observing = databases.scope()
        with(session.planning) { observing.observe(BUDGET) }
        runBlocking {
            session.planning.useRecentCurrency(BUDGET, "EUR")
            session.planning.useRecentCurrency(BUDGET, "JPY")
        }
        composeTestRule.waitUntil(5_000) { session.planning.recentCurrencies == listOf("JPY", "EUR") }
        val state = newTransaction().apply { selectedBudgetId = BUDGET }
        showNewTransaction(state, RecordingSource(), session = session)

        composeTestRule.onNodeWithContentDescription("Amount in USD. Change the currency").performClick()
        composeTestRule.waitForIdle()
        val top = { title: String ->
            composeTestRule
                .onNodeWithText(title)
                .fetchSemanticsNode()
                .boundsInRoot.top
        }
        composeTestRule.onAllNodesWithText("The account’s currency").onFirst().assertExists()
        composeTestRule.onAllNodesWithText("Recent").onFirst().assertExists()
        assertTrue(top("USD · US Dollar") < top("JPY · Japanese Yen"))
        assertTrue(top("JPY · Japanese Yen") < top("EUR · Euro"))
        assertTrue(top("EUR · Euro") < top("All currencies"))

        val search = composeTestRule.onNodeWithContentDescription("Search currencies")
        search.performTextReplacement("Germany")
        composeTestRule.onNodeWithText("EUR · Euro").assertExists()
        composeTestRule.onNodeWithText("JPY · Japanese Yen").assertDoesNotExist()
        search.performTextReplacement("yen")
        composeTestRule.onNodeWithText("JPY · Japanese Yen").assertExists()
        composeTestRule.onNodeWithText("EUR · Euro").assertDoesNotExist()
        search.performTextReplacement("gbp")
        composeTestRule.onNodeWithText("GBP · British Pound").assertExists()
        search.performTextReplacement("Switzerland")
        composeTestRule.onNodeWithText("CHF · Swiss Franc").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithContentDescription("Amount in CHF. Change the currency").assertExists()
        composeTestRule.onNodeWithText("Search currencies").assertDoesNotExist()
        composeTestRule.waitUntil(5_000) { session.planning.recentCurrencies == listOf("CHF", "JPY", "EUR") }
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp")
    fun withNoRateTheEditorAsksForOneAndSavingWaitsForIt() {
        DeviceConnectivity.report(true)
        val source = RecordingSource()
        val saves = mutableListOf<Boolean>()
        val state = newTransaction()
        showNewTransaction(state, source, onCreateTransaction = { _, addAnother -> saves += addAnother })

        typeOnKeypad(listOf(Key.Four, Key.Two, Key.Period, Key.Five))
        chooseCurrency("USD", "EUR")

        composeTestRule.onNodeWithText("What rate did your bank use?").assertExists()
        composeTestRule.onAllNodesWithText("Fetching exchange rates is off", substring = true).onFirst().assertExists()
        composeTestRule.waitUntil(5_000) { composeTestRule.onAllNodes(focusedRate).fetchSemanticsNodes().isNotEmpty() }
        composeTestRule.onNodeWithText("Use this rate").assertIsNotEnabled()
        assertEquals("0.00", state.transactionAmount)
        assertEquals("Dinner", state.transactionNotes)

        composeTestRule.onNodeWithText("Not now").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("What rate did your bank use?").assertDoesNotExist()

        composeTestRule.onNodeWithContentDescription("Save transaction").assertIsEnabled().performClick()
        composeTestRule.waitForIdle()

        assertTrue(saves.isEmpty())
        composeTestRule.onNodeWithText("What rate did your bank use?").assertExists()
        composeTestRule.onNodeWithText("Add a rate to save this transaction.").assertExists()

        composeTestRule.waitUntil(5_000) { composeTestRule.onAllNodes(focusedRate).fetchSemanticsNodes().isNotEmpty() }
        composeTestRule.onNode(focusedRate).performTextReplacement("1,1")
        composeTestRule.waitForIdle()
        assertEquals("46.75", state.transactionAmount)
        assertEquals("Dinner [FX EUR 42.50 @ 1.1 USD]", state.transactionNotes)

        composeTestRule.onNodeWithText("Use this rate").assertIsEnabled().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("What rate did your bank use?").assertDoesNotExist()
        composeTestRule.onNodeWithContentDescription("Save transaction").performClick()
        composeTestRule.waitForIdle()

        assertEquals(listOf(false), saves)
        assertTrue(source.calls.isEmpty())
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp")
    fun offlineTheEditorSaysWhyAndMakesNoRequest() {
        DeviceConnectivity.report(false)
        val source = RecordingSource()
        val state = newTransaction().apply { exchangeRateFetching = ExchangeRateFetching(enabled = true) }
        showNewTransaction(state, source)

        chooseCurrency("USD", "JPY")

        composeTestRule.onAllNodesWithText("You’re offline", substring = true).onFirst().assertExists()
        composeTestRule.onNodeWithText("What rate did your bank use?").assertExists()
        assertTrue(source.calls.isEmpty())
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp")
    fun editingShowsTheOriginalForeignAmountAndKeepsItsRate() {
        DeviceConnectivity.report(true)
        val source = RecordingSource()
        val notes = "Lunch [FX JPY 1500 @ 0.0067 USD]"
        val state =
            newTransaction().apply {
                exchangeRateFetching = ExchangeRateFetching(enabled = true)
                selectedTransactionRecordId = "lunch"
                selectedTransactionAccountId = "checking"
                selectedTransactionAmountMinor = -1_005L
                selectedTransactionNotes = notes
                transactionAmount = formatAmount(1_005)
                transactionNotes = notes
            }
        val navigation =
            AppNavigation(open = {}, reset = {}, replaceTop = {}, newTransaction = {}, selectTab = {}, back = {}, backToList = {})
        composeTestRule.setContent {
            Themed(source) {
                EditTransactionForm(
                    state,
                    navigation,
                    TandemMobileSession(TandemApiClient(), null, { 0L }),
                    emptyList(),
                    TransactionFormPickerState(),
                    onSaveTransaction = { _, _ -> },
                    onDeleteTransaction = {},
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithContentDescription("Amount in JPY. Change the currency").assertExists()
        composeTestRule.onNodeWithText("1,500").assertExists()
        composeTestRule.onNodeWithText("The rate saved with this transaction.").assertExists()
        composeTestRule.onNodeWithText("Lunch").assertExists()
        assertEquals(notes, state.transactionNotes)
        assertEquals("10.05", state.transactionAmount)
        assertTrue(source.calls.isEmpty())
    }

    @Test
    fun theKeypadTypesWholeYenAndSwitchingBackKeepsTheNumber() {
        val state = newTransaction()
        val account = TransactionCurrency("USD", 2)
        val entry = ForeignAmountEntry()
        entry.choose("JPY", state, account)
        entry.typeRate("0.0067", state, account)
        val keypad = TransactionAmountEntryState(keypadVisible = true).keypadActions(entry.amountTarget(state, account)) {}

        keypad.onDecimal?.invoke()
        "1234".forEach { keypad.onDigit(it.digitToInt()) }

        assertEquals(1_234L, entry.amountMinor)
        assertEquals("8.27", state.transactionAmount)
        assertEquals("Dinner [FX JPY 1234 @ 0.0067 USD]", state.transactionNotes)

        entry.choose("USD", state, account)
        assertEquals("1,234.00", state.transactionAmount)
        assertEquals("Dinner", state.transactionNotes)
    }

    @Test
    fun aFailedLookupFallsBackToTheSavedRateAndTodayUsesTheLatestRate() {
        val state = newTransaction().apply { exchangeRateFetching = ExchangeRateFetching(enabled = true) }
        val account = TransactionCurrency("USD", 2)
        val saved = listOf(ExchangeRate("USD", "EUR", "0.8", "2026-10-31"))
        val failing = RecordingSource(failure = ExchangeRateException.Unreachable())
        val entry = ForeignAmountEntry(currency = "EUR", amountMinor = 1_000L)

        runBlocking {
            entry.findRate(
                state,
                account,
                RateLookupContext(state.exchangeRateFetching, false, { failing }, saved, "2026-12-10"),
            )
        }

        assertEquals(RateLookup.FAILED, entry.lookup)
        assertEquals(RateOrigin.SAVED, entry.origin)
        assertEquals("1.25", entry.rateText)
        assertEquals("2026-10-31", entry.rateDate)
        assertEquals("12.50", state.transactionAmount)

        state.transactionDate = "2026-12-10"
        val latest = RecordingSource(latest = ExchangeRateDay("2026-12-09", "EUR", mapOf("USD" to "1.05")))
        runBlocking {
            entry.findRate(
                state,
                account,
                RateLookupContext(state.exchangeRateFetching, false, { latest }, saved, "2026-12-10"),
            )
        }

        assertEquals(listOf("latest EUR [USD]"), latest.calls)
        assertEquals(RateOrigin.FETCHED, entry.origin)
        assertEquals("10.50", state.transactionAmount)
    }

    private fun newTransaction() =
        AppState().apply {
            budgetDisplaySettings = USD
            transactionAmount = formatAmount(0)
            newTransactionAccountId = "checking"
            transactionAccount = "Checking"
            transactionCategory = "Groceries"
            newTransactionCategoryId = "groceries"
            transactionDate = "2026-11-02"
            transactionNotes = "Dinner"
        }

    private fun showNewTransaction(
        state: AppState,
        source: ExchangeRateSource,
        onCreateTransaction: (String?, Boolean) -> Unit = { _, _ -> },
        session: TandemMobileSession = TandemMobileSession(TandemApiClient(), null, { 0L }),
    ) {
        val navigation =
            AppNavigation(open = {}, reset = {}, replaceTop = {}, newTransaction = {}, selectTab = {}, back = {}, backToList = {})
        composeTestRule.setContent {
            Themed(source) {
                NewTransactionForm(
                    state,
                    navigation,
                    session,
                    emptyList(),
                    TransactionFormPickerState(),
                    receiptCategories = { CategoryPickerModel(emptyList(), emptyList(), emptyList(), emptyList()) },
                    onCreateTransaction = onCreateTransaction,
                )
            }
        }
        composeTestRule.waitForIdle()
    }

    @Composable
    private fun Themed(
        source: ExchangeRateSource,
        content: @Composable () -> Unit,
    ) {
        TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
            CompositionLocalProvider(LocalExchangeRateSource provides { source }, content = content)
        }
    }

    private fun typeOnKeypad(keys: List<Key>) {
        composeTestRule.onNodeWithTag(AMOUNT_KEYPAD_TAG).performKeyInput { keys.forEach { pressKey(it) } }
        composeTestRule.waitForIdle()
    }

    private fun chooseCurrency(
        from: String,
        to: String,
    ) {
        composeTestRule.onNodeWithContentDescription("Amount in $from. Change the currency").performClick()
        composeTestRule.onNodeWithContentDescription("Search currencies").performTextReplacement(to)
        composeTestRule.onNodeWithText("$to · ", substring = true).performClick()
        composeTestRule.waitForIdle()
    }

    private class RecordingSource(
        private val latest: ExchangeRateDay? = null,
        private val history: List<ExchangeRateDay> = emptyList(),
        private val failure: Exception? = null,
    ) : ExchangeRateSource {
        val calls = mutableListOf<String>()

        override suspend fun latest(
            base: String,
            symbols: Set<String>,
        ): ExchangeRateDay {
            calls += "latest $base ${symbols.sorted()}"
            failure?.let { throw it }
            return latest ?: throw ExchangeRateException.BadResponse()
        }

        override suspend fun range(
            base: String,
            symbols: Set<String>,
            from: String,
            to: String,
        ): List<ExchangeRateDay> {
            calls += "range $base ${symbols.sorted()} $from $to"
            failure?.let { throw it }
            return history
        }
    }
}
