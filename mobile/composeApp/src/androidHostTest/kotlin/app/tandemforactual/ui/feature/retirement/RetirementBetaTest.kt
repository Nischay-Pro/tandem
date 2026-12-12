package app.tandemforactual.ui.feature.retirement

import androidx.compose.runtime.Composable
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.planning.RetirementProfile
import app.tandemforactual.data.regions.global.retirement.MaritalStatus
import app.tandemforactual.data.regions.us.retirement.k401.K401
import app.tandemforactual.ui.app.AppHeader
import app.tandemforactual.ui.app.AppMenu
import app.tandemforactual.ui.app.MenuContext
import app.tandemforactual.ui.app.routes.retirementMenu
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.MainCloudStatus
import app.tandemforactual.ui.design.rows.LIST_ROW_CHEVRON_TAG
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.newPlanningTestDatabase
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class RetirementBetaTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val database = newPlanningTestDatabase()
    private val session = TandemMobileSession(TandemApiClient(), database, { 1_000L })
    private val observing = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val state = AppState().apply { selectedBudgetId = BUDGET }
    private val navigation =
        AppNavigation(open = {}, reset = {}, replaceTop = {}, newTransaction = {}, selectTab = {}, back = {}, backToList = {})

    @AfterTest
    fun close() {
        observing.cancel()
        database.close()
    }

    private fun show(content: @Composable () -> Unit) {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) { content() }
        }
    }

    private fun showHeader(route: AppRoute) =
        show {
            AppHeader(
                route = route,
                state = state,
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

    private fun showMenu() {
        val context = MenuContext(false, 0, 0, 0, 0, 0, { "" }, false, {}, {}, {}, {}, {})
        val items = listOfNotNull(retirementMenu.single().build(context))
        show {
            AppMenu(
                visible = true,
                state = state,
                syncStatus = MainCloudStatus.SYNCED,
                syncCaption = null,
                syncUpdateAvailable = false,
                items = items,
                onClose = {},
                onBudgetSettings = {},
                onSwitchBudget = {},
                onSyncCenter = {},
                onAbout = {},
                onLicenses = {},
            )
        }
    }

    private fun setUpPlan() {
        val profiles = listOf(RetirementProfile(K401.id, birthYear = 1985))
        with(session.planning) { observing.observe(BUDGET) }
        runBlocking {
            session.planning.saveRetirementSetup(BUDGET, listOf("US"), profiles, MaritalStatus.SINGLE)
            withTimeout(5_000) {
                while (session.planning.retirementProfiles != profiles) delay(10)
            }
        }
    }

    private fun assertNoticeShows() {
        composeTestRule.onNodeWithText(NOTICE, useUnmergedTree = true).assertExists()
    }

    private fun assertChevronShows() {
        composeTestRule.onAllNodesWithTag(LIST_ROW_CHEVRON_TAG, useUnmergedTree = true).assertCountEquals(1)
    }

    @Test
    fun theRetirementScreenWarnsBeforeSetup() {
        show { RetirementScreen(state, navigation, session, emptyList()) }

        composeTestRule.onNodeWithText("Track your retirement accounts", useUnmergedTree = true).assertExists()
        assertNoticeShows()
    }

    @Test
    fun theRetirementScreenWarnsOnceAPlanIsSetUp() {
        setUpPlan()
        show { RetirementScreen(state, navigation, session, emptyList()) }

        composeTestRule.onNodeWithText("Track your retirement accounts", useUnmergedTree = true).assertDoesNotExist()
        assertNoticeShows()
    }

    @Test
    fun publicPensionsWarnsToo() {
        show { PublicPensionsScreen(state, navigation, session) }

        assertNoticeShows()
    }

    @Test
    fun theRetirementTitleCarriesTheBetaBadge() {
        showHeader(AppRoute.RETIREMENT)

        composeTestRule.onNodeWithText("Retirement and savings", useUnmergedTree = true).assertExists()
        composeTestRule.onNodeWithText("Beta", useUnmergedTree = true).assertExists()
    }

    @Test
    fun otherTitlesHaveNoBetaBadge() {
        showHeader(AppRoute.RETIREMENT_SETUP)

        composeTestRule.onNodeWithText("Retirement accounts", useUnmergedTree = true).assertExists()
        composeTestRule.onNodeWithText("Beta", useUnmergedTree = true).assertDoesNotExist()
    }

    @Test
    fun thePinnedMenuEntryKeepsItsChevronBesideTheBadge() {
        showMenu()

        composeTestRule.onNodeWithText("Retirement and savings", useUnmergedTree = true).assertExists()
        composeTestRule.onNodeWithText("Beta", useUnmergedTree = true).assertExists()
        assertChevronShows()
    }

    @Test
    fun theMenuEntryUnderAllFeaturesKeepsItsChevronBesideTheBadge() {
        state.menuPins = ""
        showMenu()

        composeTestRule.onNodeWithContentDescription("Expand All features").performScrollTo().performClick()
        composeTestRule.onNodeWithText("Beta", useUnmergedTree = true).assertExists()
        assertChevronShows()
    }

    @Test
    fun aSearchResultKeepsItsChevronBesideTheBadge() {
        showMenu()

        composeTestRule.onNode(hasSetTextAction()).performTextInput("retirement")
        composeTestRule.onNodeWithText("Beta", useUnmergedTree = true).assertExists()
        assertChevronShows()
    }

    private companion object {
        const val BUDGET = "budget-1"
        const val NOTICE = "Retirement is in beta. Estimates may be wrong, so check them yourself. This isn’t financial advice."
    }
}
