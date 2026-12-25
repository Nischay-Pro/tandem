package app.tandemforactual.ui.feature.accounts

import androidx.compose.foundation.layout.Column
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.planning.AccountKind
import app.tandemforactual.ui.TestDatabases
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveAccountSummary
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import kotlin.test.Test
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class HoldingsSetUpRowTest {
    @get:Rule(order = 0)
    val databases = TestDatabases()

    @get:Rule(order = 1)
    val composeTestRule = createComposeRule()

    private val session = databases.track(TandemMobileSession(TandemApiClient(), databases.open(), { 1_000L }))
    private val navigation =
        AppNavigation(open = {}, reset = {}, replaceTop = {}, newTransaction = {}, selectTab = {}, back = {}, backToList = {})

    private fun show(vararg kinds: AccountKind) {
        val state = AppState().apply { selectedBudgetId = "budget" }
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                Column {
                    kinds.forEach { kind ->
                        HoldingsCard(state, session, navigation, LiveAccountSummary(kind.key, kind.label, 0, kind, offBudget = true))
                    }
                }
            }
        }
    }

    @Test
    fun investmentAndRetirementAccountsOfferToTrackHoldings() {
        show(AccountKind.RETIREMENT)
        composeTestRule.onNodeWithText("Track holdings").assertExists()
    }

    @Test
    fun aCryptoAccountDoesntOfferStockHoldings() {
        show(AccountKind.CRYPTO, AccountKind.SAVINGS)
        composeTestRule.onNodeWithText("Track holdings").assertDoesNotExist()
    }
}
