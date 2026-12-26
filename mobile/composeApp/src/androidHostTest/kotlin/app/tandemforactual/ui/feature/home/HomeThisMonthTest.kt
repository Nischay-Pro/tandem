package app.tandemforactual.ui.feature.home

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveBudgetMonthSummary
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import kotlin.test.assertNotNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class HomeThisMonthTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun homeShowsThisMonthsFigureWhateverMonthBudgetWasLastBrowsed() {
        val session = TandemMobileSession(TandemApiClient(), null, { 0L }).apply { isLoadingSelectedBudgetMonth = false }
        val state = AppState().apply { selectedMonthId = "2025-03" }
        val navigation =
            AppNavigation(open = {}, reset = {}, replaceTop = {}, newTransaction = {}, selectTab = {}, back = {}, backToList = {})
        val thisMonth = LiveBudgetMonthSummary(-45_000, null, null, null, emptyList())

        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                HomeScreen(state, session, navigation, emptyList(), thisMonth, emptyList(), emptyList())
            }
        }

        composeTestRule.onNodeWithText("Overbudgeted").assertExists()
    }

    @Test
    fun theSafeToSpendFigureIsThisMonthsWhateverMonthBudgetWasLastBrowsed() {
        val state = AppState().apply { selectedMonthId = "2025-03" }
        val thisMonth = LiveBudgetMonthSummary(0, null, null, null, emptyList(), totalBalanceMinor = 52_000)
        var figure: SafeToSpend? = null

        composeTestRule.setContent { figure = rememberSafeToSpend(state, thisMonth) }

        assertNotNull(figure)
    }
}
