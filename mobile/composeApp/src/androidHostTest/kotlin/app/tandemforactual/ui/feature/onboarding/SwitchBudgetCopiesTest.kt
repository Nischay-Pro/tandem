package app.tandemforactual.ui.feature.onboarding

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.tandemforactual.api.client.BudgetCatalogItem
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.store.AppPreferencesStore
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.applyFullSnapshot
import app.tandemforactual.data.store.claimBudgets
import app.tandemforactual.ui.core.session.SECOND_SERVER
import app.tandemforactual.ui.core.session.SavedServerRig
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.addServerWithPassword
import app.tandemforactual.ui.core.session.loadCachedBudgets
import app.tandemforactual.ui.core.session.newDatabase
import app.tandemforactual.ui.core.session.removeSavedServer
import app.tandemforactual.ui.core.session.seedCachedBudget
import app.tandemforactual.ui.core.session.switchToSavedServer
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.encodeCachedBudgetCatalog
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** What each budget's row says comes from the copies on the device, whatever happened to the servers. */
@RunWith(RobolectricTestRunner::class)
class SwitchBudgetCopiesTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val database: TandemDatabase = newDatabase()
    private val home = BudgetCatalogItem("budget-1", "Household", false)
    private val travel = BudgetCatalogItem("budget-2", "Travel", false)

    @Test
    fun withTwoServersEachRowSaysWhetherItsCopyIsHere() {
        show(rigWithSecondServer().session)

        awaitRow("Household, Current, Synced just now")
        composeTestRule.onNodeWithContentDescription("Travel, Not downloaded").assertExists()
        composeTestRule.onNodeWithContentDescription("Trip, Not downloaded").assertExists()
    }

    @Test
    fun removingAServerKeepsTheOtherRowsRight() {
        val session = rigWithSecondServer().session
        runBlocking { assertTrue(session.removeSavedServer(session.savedServers.single(), vault = null)) }
        show(session)

        awaitRow("Household, Current, Synced just now")
        composeTestRule.onNodeWithContentDescription("Travel, Not downloaded").assertExists()
        composeTestRule.onAllNodesWithText("Trip").assertCountEquals(0)
    }

    @Test
    fun afterARestartWithoutTheServerTheCopyStillSaysWhenItSynced() {
        rigWithSecondServer()
        val session = TandemMobileSession(TandemApiClient(), database, { 1_000L })
        runBlocking { session.loadCachedBudgets() }
        show(session)

        awaitRow("Household, Current, Synced just now")
    }

    @Test
    fun aCopyItsSavedServerNoLongerListsShowsWhicheverServerIsSignedIn() {
        val session = rigWithSecondServer(unlistedCopy = true).session
        show(session)

        awaitRow("Saved budget, Synced just now")
        composeTestRule.onNodeWithText("Only on this device").assertExists()

        composeTestRule.runOnIdle { runBlocking { assertTrue(session.switchToSavedServer(session.savedServers.single())) } }
        composeTestRule.waitForIdle()

        awaitRow("Saved budget, Synced just now")
        composeTestRule.onNodeWithText("Only on this device").assertExists()
    }

    @Test
    fun aCopyOfAnotherServerCantBeTappedAgainWhileTheSwitchRuns() {
        val rig = rigWithSecondServer(unlistedCopy = true)
        show(rig.session)
        awaitRow("Saved budget, Synced just now")
        composeTestRule.runOnIdle { rig.session.isSwitchingServer = true }
        val before = rig.requests.size

        composeTestRule.onNodeWithContentDescription("Saved budget, Synced just now").performClick()
        composeTestRule.waitForIdle()

        assertEquals(before, rig.requests.size)
    }

    @Test
    fun aServerListingNoBudgetsStillHasItsWayOut() {
        val session = SavedServerRig(database).session
        session.budgetCatalogLoaded = true
        show(session)

        composeTestRule.onNodeWithText("Sign out").assertExists()
    }

    private fun rigWithSecondServer(unlistedCopy: Boolean = false): SavedServerRig =
        runBlocking {
            seedCachedBudget(
                LocalBudgetRepository(database) { 1_000L },
                AppPreferencesStore(database),
                withPendingWrite = false,
                saveOwner = false,
            )
            SavedServerRig(database).also { rig ->
                rig.session.addServerWithPassword(SECOND_SERVER, "secret", "Phone", emptyMap())
                if (unlistedCopy) {
                    LocalBudgetRepository(database) { 1_000L }.applyFullSnapshot("old", "generation-1", "cursor-1", null, emptyList())
                    val owner =
                        rig.session.savedServers
                            .single()
                            .owner
                    rig.preferences().claimBudgets(owner, listOf("old"))
                }
                rig.session.loadCachedBudgets()
                rig.session.budgets = listOf(home, travel)
                rig.session.budgetCatalogLoaded = true
            }
        }

    private fun awaitRow(description: String) =
        composeTestRule.waitUntil(5_000) {
            composeTestRule.onAllNodesWithContentDescription(description).fetchSemanticsNodes().isNotEmpty()
        }

    private fun show(session: TandemMobileSession) {
        val state =
            AppState().apply {
                selectedBudgetId = home.budgetId
                cachedBudgetCatalogJson = encodeCachedBudgetCatalog(listOf(home, travel))
            }
        val navigation =
            AppNavigation(open = {}, reset = {}, replaceTop = {}, newTransaction = {}, selectTab = {}, back = {}, backToList = {})
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                SwitchBudgetScreen(state, session, navigation, {}, {}, {})
            }
        }
    }
}
