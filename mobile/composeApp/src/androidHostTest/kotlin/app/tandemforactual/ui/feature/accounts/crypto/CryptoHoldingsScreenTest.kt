package app.tandemforactual.ui.feature.accounts.crypto

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import app.tandemforactual.api.client.CoinCatalog
import app.tandemforactual.api.client.CryptoCoin
import app.tandemforactual.api.client.CryptoCoinPage
import app.tandemforactual.api.client.CryptoPriceSource
import app.tandemforactual.api.client.CryptoPrices
import app.tandemforactual.api.client.PriceException
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.planning.CryptoHolding
import app.tandemforactual.data.planning.saveCryptoHolding
import app.tandemforactual.data.store.BudgetDisplaySettings
import app.tandemforactual.ui.BUDGET
import app.tandemforactual.ui.TestDatabases
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.planning.CryptoMarket
import app.tandemforactual.ui.core.session.planning.LocalCryptoMarket
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.LocalKeyboardInsetOverride
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.feature.onboarding.FirstSyncScreen
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
class CryptoHoldingsScreenTest {
    @get:Rule(order = 0)
    val databases = TestDatabases()

    @get:Rule(order = 1)
    val composeTestRule = createComposeRule()

    private val database = databases.open()
    private val session = TandemMobileSession(TandemApiClient(), database, { 1_000L })
    private val opened = mutableListOf<AppRoute>()
    private val navigation =
        AppNavigation(open = { opened += it }, reset = {}, replaceTop = {}, newTransaction = {}, selectTab = {}, back = {}, backToList = {})
    private val state =
        AppState().apply {
            selectedBudgetId = BUDGET
            budgetDisplaySettings = BudgetDisplaySettings("USD", "$", 2, "comma-dot", false, null, false)
        }

    private class FakeCoinLore(
        private val prices: () -> CryptoPrices = { error("No price request expected") },
        private val coins: List<CryptoCoin> = emptyList(),
        private val coinsFail: Boolean = false,
    ) : CryptoPriceSource {
        val calls = mutableListOf<String>()

        override suspend fun coins(start: Int): CryptoCoinPage {
            calls += "coins $start"
            if (coinsFail) error("CoinLore is down")
            return CryptoCoinPage(coins, null)
        }

        override suspend fun search(query: String): List<CryptoCoin> {
            calls += "search $query"
            return listOf(CryptoCoin("93841", "PEPE", "Pepe", 35))
        }

        override suspend fun prices(ids: Set<String>): CryptoPrices {
            calls += "prices ${ids.sorted()}"
            return prices()
        }
    }

    private fun market(source: FakeCoinLore) = CryptoMarket({ source }, CoinCatalog(null, { 0L }) {}, { 10_000_000L })

    private fun holding(
        manual: Long? = null,
        price: String? = null,
    ) = CryptoHolding("c-1", "90", "BTC", "Bitcoin", "0.5", null, manual, price, price?.let { 9_000_000L })

    private fun save(vararg holdings: CryptoHolding) =
        runBlocking { holdings.forEach { checkNotNull(session.planning.writableStore(BUDGET)).saveCryptoHolding(it) } }

    private fun show(
        source: FakeCoinLore,
        content: @Composable () -> Unit = { CryptoHoldingsScreen(state, session, emptyList(), navigation) },
    ) {
        val market = market(source)
        composeTestRule.setContent {
            CompositionLocalProvider(LocalCryptoMarket provides market) {
                TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) { content() }
            }
        }
    }

    private fun waitForText(
        text: String,
        substring: Boolean = true,
    ) = composeTestRule.waitUntil(5_000) {
        composeTestRule.onAllNodesWithText(text, substring = substring).fetchSemanticsNodes().isNotEmpty()
    }

    @Test
    fun cryptoPricesStayOffUntilTurnedOnDuringSetup() {
        val saved = AppState()
        assertFalse(saved.cryptoPricesEnabled)
        assertEquals("false", saved.persistentSettings()["cryptoPricesEnabled"])
        saved.restorePersistentSettings(mapOf("cryptoPricesEnabled" to "true"))
        assertTrue(saved.cryptoPricesEnabled)
        val setup = AppState().apply { selectedBudgetId = BUDGET }
        show(FakeCoinLore()) { FirstSyncScreen(setup, session, navigation, onRetrySync = {}) }

        composeTestRule
            .onNodeWithText("Look up crypto prices")
            .performScrollTo()
            .assertIsOff()
            .performClick()
        assertTrue(setup.cryptoPricesEnabled)
    }

    @Test
    fun withPricesOffNothingIsAskedAndTheEnteredValueCounts() {
        save(holding(manual = 1_234_500, price = "40000"))
        val source = FakeCoinLore()
        show(source)

        waitForText("Value you entered")
        composeTestRule.onNodeWithText("0.5 BTC · Value you entered").assertExists()
        composeTestRule.onAllNodesWithText("12,345.00", substring = true).fetchSemanticsNodes().let { assertTrue(it.isNotEmpty()) }
        composeTestRule.onNodeWithText("Prices as of", substring = true).assertDoesNotExist()
        composeTestRule.onNodeWithText("Look up prices on CoinLore").performClick()
        assertEquals(listOf(AppRoute.CONNECTED_SERVICES), opened)
        assertEquals(emptyList(), source.calls)
    }

    @Test
    fun withPricesOnTheScreenLooksUpPricesAndSavesThem() {
        state.cryptoPricesEnabled = true
        save(holding())
        val source = FakeCoinLore(prices = { CryptoPrices(mapOf("90" to "40000"), 9_500_000L, emptySet()) })
        show(source)

        waitForText("Data provided by CoinLore")
        composeTestRule.onNodeWithText("0.5 BTC × ", substring = true).assertExists()
        composeTestRule.onNodeWithText("40,000.00", substring = true).assertExists()
        assertEquals(listOf("prices [90]"), source.calls)
        val stored = runBlocking { session.planning.backupRecords(BUDGET) }.orEmpty().single { it.second == CryptoHolding.TYPE }
        assertEquals("40000", CryptoHolding.fromJson(stored.first, stored.third).priceUsd)
    }

    @Test
    fun aBusyServerKeepsTheLastPriceAndSaysSo() {
        state.cryptoPricesEnabled = true
        save(holding(price = "39000"))
        val source = FakeCoinLore(prices = { throw PriceException.RateLimited() })
        show(source)

        waitForText("CoinLore is busy")
        composeTestRule.onNodeWithText("39,000.00", substring = true).assertExists()
        composeTestRule.onNodeWithText("Prices as of", substring = true).assertExists()
        composeTestRule.onNodeWithText("Refresh prices").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        assertEquals(listOf("prices [90]"), source.calls)
    }

    @Test
    fun anUnknownCoinIsNamed() {
        state.cryptoPricesEnabled = true
        save(holding(manual = 100))
        show(FakeCoinLore(prices = { CryptoPrices(emptyMap(), 9_500_000L, setOf("90")) }))

        waitForText("CoinLore has no price for BTC. Enter a value by hand instead.", substring = false)
        composeTestRule.onNodeWithText("0.5 BTC · Value you entered").assertExists()
    }

    /** Opens the coin picker in a low window with the keyboard up and types into its search. */
    private fun typeIntoThePicker(source: FakeCoinLore) {
        show(source) {
            CompositionLocalProvider(LocalKeyboardInsetOverride provides 600) {
                CoinPicker(true, state, LocalCryptoMarket.current, onDismiss = {}) {}
            }
        }
        composeTestRule.onNode(hasSetTextAction()).performClick().performTextInput("btc")
        composeTestRule.waitForIdle()
    }

    @Test
    @Config(qualifiers = "w924dp-h411dp-land")
    fun theOfflineMessageStaysWhileTyping() {
        typeIntoThePicker(FakeCoinLore())

        waitForText("Turn on Look up crypto prices")
    }

    @Test
    @Config(qualifiers = "w924dp-h411dp-land")
    fun theFailureMessageStaysWhileTyping() {
        state.cryptoPricesEnabled = true
        typeIntoThePicker(FakeCoinLore(coinsFail = true))

        waitForText("Couldn’t reach CoinLore")
    }

    @Test
    fun thePickerFiltersTheCoinListAndSearchesEveryCoin() {
        state.cryptoPricesEnabled = true
        val coins = listOf(CryptoCoin("90", "BTC", "Bitcoin", 1), CryptoCoin("80", "ETH", "Ethereum", 2))
        val source = FakeCoinLore(coins = coins)
        val picked = mutableListOf<CryptoCoin>()
        show(source) { CoinPicker(true, state, LocalCryptoMarket.current, onDismiss = {}) { picked += it } }

        waitForText("Bitcoin", substring = false)
        composeTestRule.onNode(hasSetTextAction()).performTextInput("eth")
        composeTestRule.onNodeWithText("Bitcoin").assertDoesNotExist()
        composeTestRule.onNodeWithText("Ethereum").performClick()
        assertEquals(listOf(coins[1]), picked)

        composeTestRule.onNode(hasSetTextAction()).performTextInput("pepe")
        composeTestRule.onNodeWithText("Search all coins for “pepe”").performClick()
        waitForText("Pepe", substring = false)
        assertEquals(listOf("coins 0", "search pepe"), source.calls)
    }

    @Test
    fun withPricesOffThePickerOnlyOffersTheTypedName() {
        val source = FakeCoinLore()
        val picked = mutableListOf<CryptoCoin>()
        show(source) { CoinPicker(true, state, LocalCryptoMarket.current, onDismiss = {}) { picked += it } }

        waitForText("Turn on Look up crypto prices")
        composeTestRule.onNode(hasSetTextAction()).performTextInput("My token")
        composeTestRule.onNodeWithText("Search all coins", substring = true).assertDoesNotExist()
        composeTestRule.onNodeWithText("Use “My token”").performClick()
        assertEquals(listOf(CryptoCoin("", "My token", "My token", null)), picked)
        assertEquals(emptyList(), source.calls)
    }
}
