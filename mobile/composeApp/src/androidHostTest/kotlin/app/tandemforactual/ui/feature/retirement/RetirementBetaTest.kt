package app.tandemforactual.ui.feature.retirement

import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import app.tandemforactual.ui.app.AppHeader
import app.tandemforactual.ui.app.MenuContext
import app.tandemforactual.ui.app.MenuRow
import app.tandemforactual.ui.app.routes.retirementMenu
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.MainCloudStatus
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import kotlin.test.Test
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class RetirementBetaTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private fun show(content: @Composable () -> Unit) {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) { content() }
        }
    }

    private fun showHeader(route: AppRoute) =
        show {
            AppHeader(
                route = route,
                state = AppState(),
                showBack = true,
                onBack = {},
                onSync = {},
                syncStatus = MainCloudStatus.OFF,
                pendingWriteStatuses = emptyList(),
                onBudget = {},
                onOpenRoute = {},
                actualConnected = true,
                liveAccounts = emptyList(),
                liveBudgetMonth = null,
                activitySelectionTotalMinor = null,
                conflictTitle = null,
            )
        }

    @Test
    fun theRetirementScreenWarnsThatItIsInBeta() {
        show { RetirementBetaNotice() }

        composeTestRule
            .onNodeWithText(
                "Retirement is in beta. Estimates may be wrong, so check them yourself. This isn’t financial advice.",
                useUnmergedTree = true,
            ).assertExists()
    }

    @Test
    fun theRetirementTitleCarriesTheBetaBadge() {
        showHeader(AppRoute.RETIREMENT)

        composeTestRule.onNodeWithText("Retirement & savings", useUnmergedTree = true).assertExists()
        composeTestRule.onNodeWithContentDescription("Beta", useUnmergedTree = true).assertExists()
    }

    @Test
    fun otherTitlesHaveNoBetaBadge() {
        showHeader(AppRoute.RETIREMENT_SETUP)

        composeTestRule.onNodeWithText("Retirement accounts", useUnmergedTree = true).assertExists()
        composeTestRule.onNodeWithContentDescription("Beta", useUnmergedTree = true).assertDoesNotExist()
    }

    @Test
    fun theMenuEntryCarriesTheBetaBadge() {
        val context = MenuContext(false, 0, 0, 0, 0, 0, { "" }, false, {}, {}, {}, {}, {})
        val item = retirementMenu.single().build(context)!!
        show { MenuRow(item) }

        composeTestRule.onNodeWithText("Retirement & savings", useUnmergedTree = true).assertExists()
        composeTestRule.onNodeWithContentDescription("Beta", useUnmergedTree = true).assertExists()
    }
}
