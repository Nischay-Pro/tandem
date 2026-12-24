package app.tandemforactual.ui

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import app.tandemforactual.api.client.BudgetCatalogItem
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.api.client.restoreStoredSession
import app.tandemforactual.ui.core.format.asUiText
import app.tandemforactual.ui.core.session.SavedServer
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.ExperienceSettings
import app.tandemforactual.ui.core.state.FinancialGoal
import app.tandemforactual.ui.core.state.HomeModule
import app.tandemforactual.ui.core.state.InterfaceMode
import app.tandemforactual.ui.design.rows.breakableAddress
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.feature.home.PersonalizeScreen
import app.tandemforactual.ui.feature.onboarding.BudgetChooserScreen
import app.tandemforactual.ui.feature.onboarding.FirstSyncCompletionAction
import app.tandemforactual.ui.feature.onboarding.ServerAddressScreen
import app.tandemforactual.ui.feature.onboarding.SwitchBudgetScreen
import app.tandemforactual.ui.feature.onboarding.WelcomeScreen
import app.tandemforactual.ui.feature.onboarding.budgetOpenButtonEnabled
import app.tandemforactual.ui.feature.onboarding.budgetPasswordRequired
import app.tandemforactual.ui.feature.onboarding.changeServerAddress
import app.tandemforactual.ui.feature.onboarding.nextSetupRoute
import app.tandemforactual.ui.feature.onboarding.shouldCheckActualLoginMethods
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class OnboardingWordingTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun welcomeMatchesTheGettingStartedFlowAndOpensItsActions() {
        var openedRoute: AppRoute? = null
        var openedSetupGuide = false
        val navigation = noOpNavigation().copy(open = { openedRoute = it })
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                WelcomeScreen(
                    AppState(),
                    TandemMobileSession(TandemApiClient(), null, { 0L }),
                    navigation,
                    onOpenSetupGuide = { openedSetupGuide = true },
                )
            }
        }

        composeTestRule.onNodeWithText("Your budget, your way.").assertExists()
        composeTestRule.onNodeWithText("FOR ACTUAL BUDGET").assertExists()
        composeTestRule.onNodeWithText("Connect to Actual. Keep your finances organized, wherever you are.").assertExists()
        composeTestRule
            .onNodeWithText("How Tandem works")
            .performClick()
        composeTestRule.waitForIdle()
        assertTrue(openedSetupGuide)
        composeTestRule.onAllNodesWithText("Connect to Actual").assertCountEquals(1)
        composeTestRule.onNodeWithText("Connect to Actual").performClick()
        assertEquals(AppRoute.SERVER_ADDRESS, openedRoute)
    }

    @Test
    fun switchBudgetOffersToConnectWhenNoServerIsSignedIn() {
        var openedRoute: AppRoute? = null
        val session = TandemMobileSession(TandemApiClient(), null, { 0L })
        session.budgetError = "Session expired".asUiText()
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                SwitchBudgetScreen(
                    AppState(),
                    session,
                    noOpNavigation().copy(open = { openedRoute = it }),
                    onRefreshBudgets = {},
                    onPrepareBudgetUnlock = {},
                    onOpenSelectedBudget = {},
                )
            }
        }

        composeTestRule.onNodeWithText("Session expired").assertExists()
        composeTestRule.onAllNodesWithText("Sign in").assertCountEquals(0)
        composeTestRule.onAllNodesWithText("Connect to Actual").assertCountEquals(1)
        composeTestRule
            .onNodeWithText("Connect to Actual")
            .performScrollTo()
            .performClick()
        assertEquals(AppRoute.SERVER_ADDRESS, openedRoute)
    }

    @Test
    fun switchBudgetWithSavedBudgetsOffersOneWayToConnect() {
        var openedRoute: AppRoute? = null
        val session = TandemMobileSession(TandemApiClient(), null, { 0L })
        session.cachedBudgets = listOf(BudgetCatalogItem("sample", "Sample household", false))
        session.budgetError = "Session expired".asUiText()
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                SwitchBudgetScreen(
                    AppState(),
                    session,
                    noOpNavigation().copy(open = { openedRoute = it }),
                    onRefreshBudgets = {},
                    onPrepareBudgetUnlock = {},
                    onOpenSelectedBudget = {},
                )
            }
        }

        composeTestRule.onNodeWithText("Sample household").assertExists()
        composeTestRule.onNodeWithText("Session expired").assertExists()
        composeTestRule.onAllNodesWithText("Sign in").assertCountEquals(0)
        composeTestRule.onAllNodesWithText("Try again").assertCountEquals(0)
        composeTestRule.onAllNodesWithText("Connect to Actual").assertCountEquals(1)
        composeTestRule
            .onNodeWithText("Connect to Actual")
            .performScrollTo()
            .performClick()
        assertEquals(AppRoute.SERVER_ADDRESS, openedRoute)
    }

    @Test
    fun switchBudgetGroupsBudgetsByServerAndAddsAnotherServer() {
        var openedRoute: AppRoute? = null
        val apiClient = TandemApiClient()
        runBlocking {
            apiClient.restoreStoredSession(
                """{"serverUrl":"https://home.example.test","token":"t","deviceId":"d","principalId":"p","budgetIds":["home"]}""",
            )
        }
        val session = TandemMobileSession(apiClient, null, { 0L })
        session.budgets = listOf(BudgetCatalogItem("home", "Household fund", false))
        session.budgetCatalogLoaded = true
        session.savedServers =
            listOf(SavedServer("https://work.example.test", "{}", "owner", listOf(BudgetCatalogItem("trip", "Travel fund", true))))
        val state = AppState().apply { serverUrl = "https://home.example.test" }
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                SwitchBudgetScreen(
                    state,
                    session,
                    noOpNavigation().copy(open = { openedRoute = it }),
                    onRefreshBudgets = {},
                    onPrepareBudgetUnlock = {},
                    onOpenSelectedBudget = {},
                )
            }
        }

        composeTestRule.onNodeWithText("home.example.test").assertExists()
        composeTestRule.onNodeWithText("Current server").assertExists()
        composeTestRule.onNodeWithText("Also signed in").assertExists()
        composeTestRule.onNodeWithText("work.example.test").assertExists()
        composeTestRule.onNodeWithText("Household fund").assertExists()
        composeTestRule.onNodeWithText("Travel fund").assertExists()
        composeTestRule
            .onNodeWithText("Add another server")
            .performScrollTo()
            .performClick()
        composeTestRule.waitForIdle()
        assertEquals(AppRoute.SERVER_ADDRESS, openedRoute)
        assertTrue(session.addingServer)
        assertEquals("", state.serverUrl)
        composeTestRule
            .onNodeWithText("Sign out")
            .performScrollTo()
            .performClick()
        assertEquals(AppRoute.SERVER_DEVICE, openedRoute)
        composeTestRule
            .onNodeWithText("Remove server")
            .performScrollTo()
            .performClick()
        composeTestRule.onNodeWithText("Remove ${breakableAddress("work.example.test")}?").assertExists()
    }

    @Test
    fun choosingAnotherBudgetRowKeepsTheOpenBudgetUnlocked() {
        val session = TandemMobileSession(TandemApiClient(), null, { 0L })
        session.budgets = listOf(BudgetCatalogItem("home", "Household fund", true), BudgetCatalogItem("trip", "Travel fund", false))
        session.budgetCatalogLoaded = true
        val state =
            AppState().apply {
                selectedBudgetId = "home"
                selectedBudget = "Household fund"
                selectedBudgetEncrypted = true
                encryptedPassword = "budget password"
            }
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                BudgetChooserScreen(
                    state,
                    session,
                    noOpNavigation(),
                    onRefreshBudgets = {},
                    onPrepareBudgetUnlock = {},
                    onOpenSelectedBudget = {},
                )
            }
        }

        composeTestRule
            .onNodeWithText("Travel fund")
            .performScrollTo()
            .performClick()
        composeTestRule
            .onNodeWithText("Household fund")
            .performScrollTo()
            .performClick()
        composeTestRule.waitForIdle()
        assertEquals("budget password", state.encryptedPassword)
    }

    @Test
    fun turningCustomHeadersOffForgetsThem() {
        val state =
            AppState().apply {
                serverUrl = "https://budget.example.com"
                serverHeaders = "X-Proxy: secret"
            }
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                ServerAddressScreen(state, noOpNavigation())
            }
        }

        composeTestRule
            .onNodeWithText("Custom headers")
            .performScrollTo()
            .performClick()
        composeTestRule.waitForIdle()
        assertEquals("", state.serverHeaders)
    }

    @Test
    fun customHeadersStayWithTheHostTheyWereTypedFor() {
        val state =
            AppState().apply {
                serverUrl = "budget.example.com"
                serverHeaders = "X-Proxy: secret"
            }

        changeServerAddress(state, "https://budget.example.com/")
        assertEquals("X-Proxy: secret", state.serverHeaders)

        changeServerAddress(state, "https://other.example.com")
        assertEquals("", state.serverHeaders)
        assertEquals("https://other.example.com", state.serverUrl)
    }

    @Test
    fun serverAddressStepHasNoExtraNoteAndOneAction() {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                ServerAddressScreen(AppState(), noOpNavigation())
            }
        }

        composeTestRule.onNodeWithText("Nothing else to install", substring = true).assertDoesNotExist()
        composeTestRule.onNodeWithContentDescription("Setup progress. Step 1 of 4: Server.").assertExists()
        composeTestRule.onAllNodesWithText("Continue").assertCountEquals(1)
    }

    @Test
    fun signInWaitsUntilTheServerAddressFieldIsDoneBeforeCheckingTheGateway() {
        assertFalse(shouldCheckActualLoginMethods("https://budget.example.com", serverUrlFocused = true))
        assertTrue(shouldCheckActualLoginMethods("https://budget.example.com", serverUrlFocused = false))
        assertFalse(shouldCheckActualLoginMethods("budget.example.com", serverUrlFocused = false))
    }

    @Test
    fun firstSyncLeadsToPermissionsOnceThenPersonalization() {
        val state = AppState().apply { selectedBudgetId = "budget-1" }
        val route = mutableStateOf(AppRoute.FIRST_SYNC)
        val navigation = noOpNavigation().copy(open = { route.value = it })
        val syncComplete = mutableStateOf(false)

        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                FirstSyncCompletionAction(state, navigation, syncComplete.value, onComplete = {})
            }
        }

        composeTestRule.onNodeWithText("Done").assertIsNotEnabled()
        composeTestRule.runOnIdle { syncComplete.value = true }
        composeTestRule.onNodeWithText("Done").assertIsEnabled().performClick()
        assertEquals(AppRoute.PERMISSIONS, route.value)
        assertFalse(state.hasCompletedSyncOnboarding)
        state.permissionsReviewed = true
        assertEquals(AppRoute.PERSONALIZE, nextSetupRoute(state))
        state.updateExperience { it.copy(personalizationDeferred = true) }
        assertEquals(AppRoute.SETUP_COMPLETE, nextSetupRoute(state))
    }

    @Test
    fun openingAnotherBudgetAfterSetupGoesStraightHomeWithTheSamePersonalization() {
        val state = AppState().apply { selectedBudgetId = "first" }
        state.updateExperience { it.copy(personalizationDeferred = true) }
        state.hasCompletedSyncOnboarding = true
        state.selectedBudgetId = "second"
        var tab: AppRoute? = null
        var opened: AppRoute? = null
        val navigation = noOpNavigation().copy(open = { opened = it }, selectTab = { tab = it })

        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                FirstSyncCompletionAction(state, navigation, syncComplete = true, onComplete = {})
            }
        }

        composeTestRule.onNodeWithText("Done").performClick()
        assertEquals(AppRoute.HOME, tab)
        assertEquals(null, opened)
        assertTrue(state.experience?.personalizationDeferred == true)
    }

    @Test
    fun justConnectingAsksNothingAndLandsOnHome() {
        val state = AppState().apply { selectedBudgetId = "budget-1" }
        var tab: AppRoute? = null
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                PersonalizeScreen(state, noOpNavigation().copy(reset = { tab = it }))
            }
        }

        composeTestRule.onNodeWithText("Want Tandem tailored to you?").assertExists()
        composeTestRule.onNodeWithContentDescription("Step 1 of 5").assertExists()
        composeTestRule.onNodeWithText("Continue").assertIsNotEnabled()
        composeTestRule.onNodeWithText("Just connect to Actual").performClick()
        composeTestRule.onNodeWithText("Continue").performClick()
        assertEquals(AppRoute.HOME, tab)
        assertEquals(ExperienceSettings(personalizationDeferred = true), state.experience)
        assertTrue(state.hasCompletedSyncOnboarding)
    }

    @Test
    fun choosingAllFiveGoalsWalksThroughFocusModeAndTools() {
        val state = AppState().apply { selectedBudgetId = "budget-1" }
        var tab: AppRoute? = null
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                PersonalizeScreen(state, noOpNavigation().copy(reset = { tab = it }))
            }
        }

        composeTestRule.onNodeWithText("Personalize Tandem").performClick()
        composeTestRule.onNodeWithText("Continue").performClick()
        listOf("Stay organized", "Get control of my spending", "Pay down debt", "Save for something", "Analyze my finances")
            .forEach { composeTestRule.onNodeWithText(it).performScrollTo().performClick() }
        composeTestRule.onNodeWithText("Continue").performClick()
        composeTestRule.onNodeWithText("What should Tandem focus on first?").assertExists()
        composeTestRule.onNodeWithText("Recommended").assertExists()
        composeTestRule.onNodeWithText("Continue").performClick()
        composeTestRule.onNodeWithText("Advanced").performClick()
        composeTestRule.onNodeWithText("Continue").performClick()
        composeTestRule.onNodeWithText("Suggested for you").assertExists()
        composeTestRule.onAllNodesWithText("Add")[0].performClick()
        composeTestRule.onNodeWithText("Added").assertExists()
        composeTestRule.onNodeWithText("Open Home").performClick()

        assertEquals(AppRoute.HOME, tab)
        assertEquals(InterfaceMode.ADVANCED, state.interfaceMode)
        val experience = checkNotNull(state.experience)
        assertEquals(FinancialGoal.entries.toSet(), experience.selectedGoals)
        assertEquals(FinancialGoal.ORGANIZE, experience.primaryGoal)
        assertEquals(listOf(HomeModule.REVIEW_INBOX), experience.pinnedModules)
    }

    @Test
    fun oneGoalSkipsTheFocusStep() {
        val state = AppState().apply { selectedBudgetId = "budget-1" }
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) { PersonalizeScreen(state, noOpNavigation()) }
        }
        composeTestRule.onNodeWithText("Personalize Tandem").performClick()
        composeTestRule.onNodeWithText("Continue").performClick()
        composeTestRule.onNodeWithText("Pay down debt").performScrollTo().performClick()
        composeTestRule.onNodeWithText("Continue").performClick()
        composeTestRule.onNodeWithText("How much detail would you like?").assertExists()
        assertEquals(FinancialGoal.DEBT, state.experience?.emphasis)
        composeTestRule.onAllNodesWithContentDescription("Back")[0].performClick()
        composeTestRule.onNodeWithText("What would you like to do with your money?").assertExists()
    }

    @Test
    fun encryptedBudgetPasswordIsRequiredBeforeOpeningAnUncachedBudget() {
        assertTrue(budgetPasswordRequired(isEncrypted = true, hasUnlockedPassword = false))
        assertFalse(budgetPasswordRequired(isEncrypted = true, hasUnlockedPassword = true))
        assertFalse(budgetPasswordRequired(isEncrypted = false, hasUnlockedPassword = false))
        assertFalse(
            budgetOpenButtonEnabled(
                selectedBudgetAvailable = true,
                loadingBudgets = false,
                hasCachedSnapshot = false,
                passwordRequired = true,
                budgetPassword = "",
            ),
        )
        assertTrue(
            budgetOpenButtonEnabled(
                selectedBudgetAvailable = true,
                loadingBudgets = false,
                hasCachedSnapshot = false,
                passwordRequired = true,
                budgetPassword = "budget password",
            ),
        )
    }

    private fun noOpNavigation() =
        AppNavigation(
            open = {},
            reset = {},
            replaceTop = {},
            newTransaction = {},
            selectTab = {},
            back = {},
            backToList = {},
        )
}
