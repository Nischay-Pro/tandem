package app.tandemforactual.ui.feature.budget

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.counting.CountingOptions
import app.tandemforactual.data.planning.AccountKind
import app.tandemforactual.data.planning.CryptoHolding
import app.tandemforactual.data.planning.Holding
import app.tandemforactual.data.planning.RetirementProfile
import app.tandemforactual.data.planning.saveCryptoHolding
import app.tandemforactual.ui.TestDatabases
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.countingSetup
import app.tandemforactual.ui.design.templates.PageColumn
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

private const val BUDGET = "counting-budget"

private val SWITCHES =
    listOf(
        "Retirement accounts",
        "Crypto",
        "Investments",
        "Loans and mortgages",
        "Contributions and loan payments",
        "Hidden categories",
    )

@RunWith(RobolectricTestRunner::class)
class WhatCountsSectionsTest {
    @get:Rule(order = 0)
    val databases = TestDatabases()

    @get:Rule(order = 1)
    val composeTestRule = createComposeRule()

    private val session = databases.track(TandemMobileSession(TandemApiClient(), databases.open(), { 1_000L }))
    private val state = AppState().apply { selectedBudgetId = BUDGET }

    init {
        with(session.planning) { databases.scope().observe(BUDGET) }
    }

    private fun show() {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                PageColumn { WhatCountsSections(state, session) }
            }
        }
    }

    @Test
    fun everySwitchStartsOnUnderItsHeadingWithActualsDefaultsExplained() {
        show()
        val isHeading = SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading)
        composeTestRule.onNode(hasText("What counts in totals") and isHeading).assertExists()
        SWITCHES.forEach { composeTestRule.onNodeWithText(it).performScrollTo().assertIsOn() }
        composeTestRule.onNodeWithText("Net worth").assertExists()
        composeTestRule.onNodeWithText("Spending").assertExists()
        composeTestRule.onNodeWithText("These are Actual’s defaults", substring = true).performScrollTo().assertExists()
    }

    @Test
    fun turningASwitchOffSavesItForTheBudget() {
        show()
        composeTestRule.onNodeWithText("Crypto").performScrollTo().performClick()
        composeTestRule.waitUntil(5_000) { !session.planning.countingOptions.cryptoInNetWorth }
        composeTestRule.onNodeWithText("Hidden categories").performScrollTo().performClick()
        composeTestRule.waitUntil(5_000) { !session.planning.countingOptions.hiddenCategoriesInSpending }
        composeTestRule.onNodeWithText("Crypto").performScrollTo().assertIsOff()
        assertEquals(CountingOptions(cryptoInNetWorth = false, hiddenCategoriesInSpending = false), session.planning.countingOptions)
    }

    @Test
    fun theSwitchesCantChangeWhileEditingIsLocked() {
        state.lockEditing = true
        show()
        SWITCHES.forEach { composeTestRule.onNodeWithText(it).performScrollTo().assertIsNotEnabled() }
    }

    @Test
    fun pensionPlansAndCoinsDecideAccountKindsButHealthPlansAndStockHoldingsDont() {
        runBlocking {
            session.planning.saveRetirementProfiles(
                BUDGET,
                listOf(
                    RetirementProfile("us-401k", accountIds = listOf("ira")),
                    RetirementProfile("us-health-fsa", accountIds = listOf("fsa")),
                    RetirementProfile("us-hsa", accountIds = listOf("hsa")),
                    RetirementProfile("retired-plan", accountIds = listOf("gone")),
                ),
            )
            session.planning.planningStore(BUDGET)?.saveCryptoHolding(
                CryptoHolding("btc", "90", "BTC", "Bitcoin", "1", "coins", null, null, null),
            )
            session.planning.planningStore(BUDGET)?.saveCryptoHolding(
                CryptoHolding("eth", "80", "ETH", "Ethereum", "1", "mixed", null, null, null),
            )
            session.planning.saveHolding(BUDGET, Holding("vti", "mixed", "VTI", "2", 50_000))
            session.planning.saveCountingOptions(BUDGET, CountingOptions(debtsInNetWorth = false))
            val planning = session.planning

            fun loaded() =
                listOf(
                    planning.retirementProfiles.size == 4,
                    planning.cryptoAccountIds.size == 2,
                    planning.holdings.isNotEmpty(),
                    !planning.countingOptions.debtsInNetWorth,
                ).all { it }
            withTimeout(5_000) { while (!loaded()) delay(10) }
        }
        val setup = session.planning.countingSetup()
        assertEquals(mapOf("ira" to AccountKind.RETIREMENT, "coins" to AccountKind.CRYPTO), setup.linkedKinds)
        assertEquals(CountingOptions(debtsInNetWorth = false), setup.options)
    }
}
