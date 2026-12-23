package app.tandemforactual.ui.app.shell

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.tandemforactual.api.client.ActualLoginMethods
import app.tandemforactual.data.planning.PlanningCipher
import app.tandemforactual.data.planning.PlanningStore
import app.tandemforactual.data.planning.SavingsGoal
import app.tandemforactual.ui.core.session.ANA
import app.tandemforactual.ui.core.session.BEN
import app.tandemforactual.ui.core.session.PEOPLE_SERVER
import app.tandemforactual.ui.core.session.PeopleRig
import app.tandemforactual.ui.core.session.ownerOf
import app.tandemforactual.ui.core.session.signInWithApiKey
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

private const val NEW_ADDRESS = "https://new.example.test"

@RunWith(RobolectricTestRunner::class)
class SignInQuestionDialogTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val rig = PeopleRig()
    private val state =
        AppState().apply {
            selectedBudgetId = "budget-1"
            selectedBudget = "Home"
            serverUrl = NEW_ADDRESS
            actualPassword = "typed"
        }
    private val passwordOnly =
        ActualLoginMethods(apiKeys = false, bootstrapped = true, loginMethod = "password", availableLoginMethods = emptyList())
    private var landedOn: AppRoute? = null

    /** How many requests to open a page another page change still turns away. */
    private var busyRequests = 0
    private var route by mutableStateOf(AppRoute.SIGN_IN)
    private val navigation =
        AppNavigation(
            open = {
                if (busyRequests > 0) {
                    busyRequests -= 1
                } else {
                    landedOn = it
                    route = it
                }
            },
            reset = { landedOn = it },
            replaceTop = {},
            newTransaction = {},
            selectTab = {},
            back = {},
            backToList = {},
        )

    private fun askAs(
        person: String,
        withPendingWrite: Boolean = false,
    ) {
        runBlocking {
            rig.signIn(ANA)
            rig.saveBudget(ownerOf(ANA), withPendingWrite)
            PlanningStore(rig.database.planningRecordDao(), "budget-1", PlanningCipher(PlanningCipher.newKey())) { 1L }
                .put("goal-1", SavingsGoal.TYPE, JsonObject(emptyMap()))
            if (withPendingWrite) rig.server.goneHosts += "people.example.test"
            assertFalse(rig.session.signInWithApiKey(NEW_ADDRESS, "token-$person"))
        }
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                SignInQuestionDialog(state, rig.session, navigation, route, rememberCoroutineScope())
            }
        }
    }

    /** Waits with the app idle, since a change the test makes itself reaches waiting code only then. */
    private fun waitFor(condition: () -> Boolean) =
        composeTestRule.waitUntil(5_000) {
            composeTestRule.waitForIdle()
            condition()
        }

    @Test
    fun cancellingKeepsTheOldSignIn() {
        askAs(ANA)
        composeTestRule.onNodeWithText("Home: 1 goal").assertExists()

        composeTestRule.onNodeWithText("Cancel").performClick()

        waitFor { rig.session.signInQuestion == null }
        assertEquals(PEOPLE_SERVER, rig.session.apiClient.currentServerUrl)
        assertNull(landedOn)
    }

    @Test
    fun changesNothingCanSendAnyMoreAreNamedWithTheWayBack() {
        askAs(ANA, withPendingWrite = true)

        composeTestRule.onNodeWithText("Home has changes made on this device that never reached Actual", substring = true).assertExists()
        composeTestRule.onNodeWithText("no longer has the budget: $PEOPLE_SERVER.", substring = true).assertExists()
    }

    @Test
    fun continuingFinishesTheSignIn() {
        askAs(ANA)

        composeTestRule.onNodeWithText("Delete and sign in").performClick()

        waitFor { landedOn == AppRoute.BUDGET_CHOOSER }
        assertEquals(NEW_ADDRESS, rig.session.apiClient.currentServerUrl)
        assertEquals("", state.actualPassword)
    }

    @Test
    fun aFailureAwayFromTheSignInScreenOpensItAndShowsWhy() {
        route = AppRoute.HOME
        state.serverUrl = PEOPLE_SERVER
        askAs(ANA)
        rig.server.signInsWork = false

        composeTestRule.onNodeWithText("Delete and sign in").performClick()

        waitFor { landedOn == AppRoute.SIGN_IN }
        assertEquals(NEW_ADDRESS, state.serverUrl)
        assertNull(rig.session.signInError)
        rig.session.actualLoginMethods = passwordOnly
        waitFor { rig.session.signInError != null }
    }

    @Test
    fun aFailureDuringAnotherPageChangeStillOpensTheSignInScreen() {
        route = AppRoute.HOME
        askAs(ANA)
        rig.server.signInsWork = false
        busyRequests = 2

        composeTestRule.onNodeWithText("Delete and sign in").performClick()

        waitFor { landedOn == AppRoute.SIGN_IN }
        rig.session.actualLoginMethods = passwordOnly
        waitFor { rig.session.signInError != null }
    }

    @Test
    fun aSignInScreenThatNeverOpensIsNotAskedForForever() {
        route = AppRoute.HOME
        askAs(ANA)
        rig.server.signInsWork = false
        busyRequests = 20

        composeTestRule.onNodeWithText("Delete and sign in").performClick()

        waitFor { busyRequests < 20 }
        repeat(20) {
            composeTestRule.mainClock.advanceTimeBy(1_000)
            composeTestRule.waitForIdle()
        }
        assertEquals(17, busyRequests)
        assertNull(landedOn)
    }

    @Test
    fun openingAnotherPageMeanwhileStopsAskingForTheSignInScreen() {
        route = AppRoute.HOME
        askAs(ANA)
        rig.server.signInsWork = false
        busyRequests = 20
        composeTestRule.onNodeWithText("Delete and sign in").performClick()
        waitFor { busyRequests < 20 }

        var turnedAway = 0
        composeTestRule.runOnIdle {
            route = AppRoute.ACCOUNTS
            turnedAway = busyRequests
        }
        composeTestRule.waitForIdle()
        repeat(5) {
            composeTestRule.mainClock.advanceTimeBy(1_000)
            composeTestRule.waitForIdle()
        }

        assertEquals(turnedAway, busyRequests)
        assertEquals(AppRoute.ACCOUNTS, route)
    }

    @Test
    fun leavingTheSignInScreenEarlyForgetsTheFailure() {
        route = AppRoute.HOME
        askAs(ANA)
        rig.server.signInsWork = false
        composeTestRule.onNodeWithText("Delete and sign in").performClick()
        waitFor { landedOn == AppRoute.SIGN_IN }
        composeTestRule.waitForIdle()

        composeTestRule.runOnIdle { route = AppRoute.HOME }
        composeTestRule.waitForIdle()
        composeTestRule.runOnIdle {
            route = AppRoute.SIGN_IN
            rig.session.actualLoginMethods = passwordOnly
        }
        composeTestRule.waitForIdle()

        assertNull(rig.session.signInError)
    }

    @Test
    fun aFailureOnTheSignInScreenStaysThere() {
        askAs(ANA)
        rig.server.signInsWork = false

        composeTestRule.onNodeWithText("Delete and sign in").performClick()

        waitFor { rig.session.signInError != null && !rig.session.isSigningIn }
        assertNull(landedOn)
    }

    @Test
    fun someoneElseSeesNoBudgetNameOrPlan() {
        askAs(BEN)

        composeTestRule.onNodeWithText("Budgets saved here under another sign-in", substring = true).assertExists()
        composeTestRule.onAllNodesWithText("Home", substring = true).assertCountEquals(0)
        composeTestRule.onAllNodesWithText("1 goal", substring = true).assertCountEquals(0)
        composeTestRule.onNodeWithText("To keep them, cancel", substring = true).assertExists()
    }
}
