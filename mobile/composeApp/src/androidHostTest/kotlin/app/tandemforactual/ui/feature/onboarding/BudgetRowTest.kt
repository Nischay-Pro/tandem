@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.onboarding

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.height
import app.tandemforactual.api.client.BudgetCatalogItem
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.ui.app.shell.headerShowsBack
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.platform.DeviceConnectivity
import app.tandemforactual.ui.core.session.BudgetCopyState
import app.tandemforactual.ui.core.session.SampleBudget
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.InterfaceMode
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_server_switch_blocked_pending
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class BudgetRowTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val navigation =
        AppNavigation(open = {}, reset = {}, replaceTop = {}, newTransaction = {}, selectTab = {}, back = {}, backToList = {})

    @Test
    fun everyRowSaysOneThingAndReadsOutWhatItsIconsShow() {
        show { AllRows(BudgetRowStates(copies, offline = false, nowEpochMs = NOW)) }

        listOf("Synced 5 min ago", "Not downloaded", "2 changes waiting", "Needs review", "Changes waiting", "Locked")
            .forEach { composeTestRule.onNodeWithText(it).assertExists() }
        listOf(
            "Home, Current, Synced 5 min ago",
            "Travel, Encrypted, Not downloaded",
            "Shop, 2 changes waiting",
            "Garden, Needs review",
            "Family, Encrypted, Changes waiting",
            "Savings, Encrypted, Locked",
        ).forEach { composeTestRule.onNodeWithContentDescription(it).assertExists() }
    }

    @Test
    fun aSampleRowSaysItStaysOnThisDeviceInsteadOfWhenItSynced() {
        val sample = BudgetCatalogItem(SampleBudget.ENVELOPE.budgetId, "Sample budget", false)
        val synced = mapOf(sample.budgetId to BudgetCopyState(downloaded = true, lastSyncedAtEpochMs = NOW - FIVE_MINUTES))
        show { BudgetRow(sample, BudgetRowStates(synced, offline = false, nowEpochMs = NOW)) {} }

        composeTestRule.onNodeWithText("Sample data \u00b7 stays on this device").assertExists()
        composeTestRule.onAllNodesWithText("Synced 5 min ago").assertCountEquals(0)
    }

    @Test
    fun aCopyOnlyOnThisDeviceSaysSoUnlessItsHeadingDoes() {
        val budget = BudgetCatalogItem("home", "Home", false)
        val gone =
            mapOf(budget.budgetId to BudgetCopyState(downloaded = true, lastSyncedAtEpochMs = NOW - FIVE_MINUTES, onlyHere = true))
        val states = BudgetRowStates(gone, offline = false, nowEpochMs = NOW)
        val rows = mutableStateOf(states)
        show { BudgetRow(budget, rows.value) {} }

        composeTestRule.onNodeWithText("Only on this device \u00b7 Synced 5 min ago").assertExists()

        rows.value = states.underOnlyHereHeading()
        composeTestRule.onNodeWithText("Synced 5 min ago").assertExists()
    }

    @Test
    fun theSignInStepSaysConnectingRemovesASampleOnlyWhileOneIsOpen() {
        val sample = AppState().apply { selectedBudgetId = SampleBudget.ENVELOPE.budgetId }
        show { SampleRemovalNote(sample) }
        composeTestRule.onNodeWithText("Connecting to a server removes the sample from this device.").assertExists()
    }

    @Test
    fun theSignInStepSaysNothingAboutASampleForAnOwnBudget() {
        show { SampleRemovalNote(AppState().apply { selectedBudgetId = "home" }) }
        composeTestRule.onAllNodesWithText("Connecting to a server removes the sample from this device.").assertCountEquals(0)
    }

    @Test
    fun theConnectionQuestionsArePendingOnlyForAnOwnBudgetNeitherFinishedNorAsked() {
        val states = listOf(true, false)
        for (own in states) {
            for (completed in states) {
                for (asked in states) {
                    assertEquals(
                        "own=$own completed=$completed asked=$asked",
                        own && !completed && !asked,
                        connectionsPending(own, completed, asked),
                    )
                }
            }
        }
    }

    @Test
    fun setupIsUnfinishedOnlyForAnOwnBudgetBeforeItsEnd() {
        assertTrue(setupUnfinished(AppState().apply { selectedBudgetId = "home" }))
        assertFalse(setupUnfinished(AppState().apply { selectedBudgetId = "home" }.also { it.hasCompletedSyncOnboarding = true }))
        assertFalse(setupUnfinished(AppState().apply { selectedBudgetId = "home" }.also { it.connectionsAsked = true }))
        assertFalse(setupUnfinished(AppState().apply { selectedBudgetId = SampleBudget.ENVELOPE.budgetId }))
        assertFalse(setupUnfinished(AppState()))
    }

    @Test
    fun rowsWithTheSameAmountToSayAreTheSameHeight() {
        show { AllRows(BudgetRowStates(copies, offline = false, nowEpochMs = NOW)) }

        val heights =
            listOf(
                "Home, Current, Synced 5 min ago",
                "Travel, Encrypted, Not downloaded",
                "Shop, 2 changes waiting",
                "Garden, Needs review",
                "Savings, Encrypted, Locked",
            ).map { composeTestRule.onNodeWithContentDescription(it).getUnclippedBoundsInRoot().height }
        assertEquals(1, heights.distinct().size)
    }

    @Test
    fun aRowGrowsWithTheTextInsteadOfCuttingItOff() {
        val long = BudgetCatalogItem("long", "Household and family travel savings budget", false)
        val fontScale = mutableStateOf(1f)
        show {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale = fontScale.value)) {
                BudgetRow(long, BudgetRowStates(emptyMap(), offline = false, nowEpochMs = NOW)) {}
            }
        }
        val row = composeTestRule.onNodeWithContentDescription(long.name)

        fontScale.value = 2f
        composeTestRule.waitForIdle()

        val name = composeTestRule.onNodeWithText(long.name, useUnmergedTree = true).getUnclippedBoundsInRoot()
        val grown = row.getUnclippedBoundsInRoot()
        assertTrue(name.top >= grown.top)
        assertTrue(name.bottom <= grown.bottom)
    }

    @Test
    fun aBudgetNotOnThisDeviceYetSaysWhyItWontOpenOffline() {
        val missing = mutableStateOf<BudgetCatalogItem?>(budgets.first { it.name == "Travel" })
        show { SwitchRefusals(TandemMobileSession(TandemApiClient(), null, { NOW }), budgets, missing) {} }

        composeTestRule.onNodeWithText("Not on this device yet").assertExists()
        composeTestRule.onNodeWithText("Travel has to be downloaded before it opens. Connect to the internet and try again.").assertExists()
        composeTestRule.onNodeWithText("Close").performClick()
        composeTestRule.waitForIdle()

        assertNull(missing.value)
        composeTestRule.onNodeWithText("Not on this device yet").assertDoesNotExist()
    }

    @Test
    fun tappingABudgetThatIsntHereOfflineExplainsInsteadOfOpening() {
        DeviceConnectivity.report(false)
        val session = TandemMobileSession(TandemApiClient(), null, { NOW })
        session.cachedBudgets = budgets
        var opened: String? = null
        show { SwitchBudgetScreen(AppState(), session, navigation, {}, { opened = it.name }) { opened = it.name } }
        composeTestRule.waitUntil(5_000) {
            composeTestRule.onAllNodesWithContentDescription("Shop, Not downloaded").fetchSemanticsNodes().isNotEmpty()
        }

        composeTestRule.onNodeWithText("Shop").performClick()

        composeTestRule.onNodeWithText("Not on this device yet").assertExists()
        assertNull(opened)
    }

    @After
    fun forgetConnectivity() = DeviceConnectivity.report(null)

    @Test
    fun aBudgetThatIsntHereCantOpenOffline() {
        val offline = BudgetRowStates(copies, offline = true, nowEpochMs = NOW)

        assertTrue(offline.cannotOpen(budgets.first { it.name == "Travel" }))
        assertFalse(offline.cannotOpen(budgets.first { it.name == "Home" }))
        assertFalse(BudgetRowStates(copies, offline = false, nowEpochMs = NOW).cannotOpen(budgets.first { it.name == "Travel" }))
    }

    @Test
    fun theChosenBudgetIsSelectedInAChooser() {
        show { BudgetRow(budgets.first(), BudgetRowStates(copies, offline = false, nowEpochMs = NOW), chosen = true) {} }

        composeTestRule.onNodeWithContentDescription("Home, Synced 5 min ago").assertIsSelected()
    }

    @Test
    fun aRefusedSwitchLeadsToTheBudgetHoldingItUp() {
        val session = TandemMobileSession(TandemApiClient(), null, { NOW })
        session.cachedBudgets = budgets
        var opened: String? = null
        show { SwitchBudgetScreen(AppState(), session, navigation, {}, { opened = it.name }) { opened = it.name } }
        composeTestRule.runOnIdle {
            session.serverSwitchError = uiText(Res.string.session_server_switch_blocked_pending, "Shop")
            session.serverSwitchHeldUpBy = "shop"
        }

        composeTestRule.onNodeWithText("Nothing changed").assertExists()
        composeTestRule.onNodeWithText("Open Shop").performClick()
        composeTestRule.waitForIdle()

        assertEquals("Shop", opened)
        assertNull(session.serverSwitchError)
    }

    @Test
    fun tappingTheCurrentBudgetOpensIt() {
        val session = TandemMobileSession(TandemApiClient(), null, { NOW })
        session.cachedBudgets = budgets
        val state = AppState().apply { selectedBudgetId = "home" }
        var opened: String? = null
        show { SwitchBudgetScreen(state, session, navigation, {}, {}) { opened = it.budgetId } }

        composeTestRule.onNodeWithText("Home").performClick()
        composeTestRule.waitForIdle()

        assertEquals("home", opened)
    }

    @Test
    fun switchBudgetShowsABackButtonOnlyWithAPageBehindIt() {
        assertFalse(headerShowsBack(AppRoute.SWITCH_BUDGET, pages = 1, InterfaceMode.MINIMAL))
        assertTrue(headerShowsBack(AppRoute.SWITCH_BUDGET, pages = 2, InterfaceMode.MINIMAL))
        assertFalse(headerShowsBack(AppRoute.HOME, pages = 1, InterfaceMode.MINIMAL))
    }

    @Composable
    private fun AllRows(states: BudgetRowStates) {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            budgets.forEach { BudgetRow(it, states, current = it.budgetId == "home") {} }
        }
    }

    private fun show(content: @Composable () -> Unit) =
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) { content() }
        }

    private companion object {
        const val NOW = 1_000_000_000L
        const val FIVE_MINUTES = 5 * 60_000L

        val budgets =
            listOf(
                BudgetCatalogItem("home", "Home", false),
                BudgetCatalogItem("travel", "Travel", true),
                BudgetCatalogItem("shop", "Shop", false),
                BudgetCatalogItem("garden", "Garden", false),
                BudgetCatalogItem("family", "Family", true),
                BudgetCatalogItem("locked", "Savings", true),
            )
        val copies =
            mapOf(
                "home" to BudgetCopyState(downloaded = true, lastSyncedAtEpochMs = NOW - FIVE_MINUTES),
                "travel" to BudgetCopyState(downloaded = false),
                "shop" to BudgetCopyState(downloaded = true, lastSyncedAtEpochMs = NOW, waiting = 2),
                "garden" to BudgetCopyState(downloaded = true, waiting = 1, needsReview = true),
                "family" to BudgetCopyState(downloaded = true, waitingUncounted = true),
                "locked" to BudgetCopyState(downloaded = true, locked = true),
            )
    }
}
