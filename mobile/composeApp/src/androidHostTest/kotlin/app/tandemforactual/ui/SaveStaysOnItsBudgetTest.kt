package app.tandemforactual.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.planning.SharedBill
import app.tandemforactual.data.planning.SharedBillMember
import app.tandemforactual.data.planning.sharedBills
import app.tandemforactual.data.store.AppPreferencesStore
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.ui.core.session.FIRST_PRINCIPAL
import app.tandemforactual.ui.core.session.FIRST_SERVER
import app.tandemforactual.ui.core.session.SplitDeleteFlowTest
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.firstOwner
import app.tandemforactual.ui.core.session.loadBudgets
import app.tandemforactual.ui.core.session.memoryCredentialStore
import app.tandemforactual.ui.core.session.restoreStoredSession
import app.tandemforactual.ui.core.session.seedCachedBudget
import app.tandemforactual.ui.core.session.storedSession
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.feature.rules.BudgetCategoryLearning
import app.tandemforactual.ui.feature.sharedbills.TaggingRulesCard
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val FIRST = "budget-1"
private const val OTHER = "budget-2"

/** A save that is still going keeps to the budget it was asked for when another one is opened. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp")
class SaveStaysOnItsBudgetTest {
    @get:Rule(order = 0)
    val databases = TestDatabases()

    @get:Rule(order = 1)
    val composeTestRule = createComposeRule()

    private val database = databases.open()
    private val server = SplitDeleteFlowTest.PlainActualServer()
    private val session =
        databases.track(
            TandemMobileSession(
                TandemApiClient(http = server.http, budgetFiles = SplitDeleteFlowTest.FilesOnDisk()),
                database,
                { 1_000L },
                memoryCredentialStore(storedSession(FIRST_SERVER, FIRST_PRINCIPAL)),
            ),
        )
    private val state = AppState().apply { selectedBudgetId = FIRST }
    private val bill =
        SharedBill(
            id = "bill-1",
            name = "Flat rent",
            tag = "rent",
            members =
                listOf(
                    SharedBillMember("Alex", "rent-alex", 45_000, matchText = "Zelle from Alex"),
                    SharedBillMember("Sam", "rent-sam", 45_000, matchText = "Venmo Sam"),
                ),
            startMonth = "2026-11",
        )

    private fun signInWithTheBill() {
        runBlocking {
            val preferences = AppPreferencesStore(database)
            seedCachedBudget(LocalBudgetRepository(database) { 1_000L }, preferences, withPendingWrite = false, saveOwner = false)
            preferences.putValue(AppPreferencesStore.ACTIVE_SERVER_KEY, firstOwner)
            session.restoreStoredSession()
            session.loadBudgets()
            session.planning.saveSharedBill(FIRST, bill)
        }
    }

    @Test
    fun aPaymentTextChangedWhileItsRuleIsMadeStillNeedsOne() {
        signInWithTheBill()
        var reports = 0
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                TaggingRulesCard(state, session, bill, { reports++ }, {})
            }
        }
        val answer = CompletableDeferred<Unit>()
        server.hold = answer

        composeTestRule.onNodeWithText("Create tagging rules").performClick()
        composeTestRule.waitUntil(30_000) { server.held.isCompleted }
        val renamed = bill.members.map { if (it.tag == "rent-alex") it.copy(matchText = "Transfer from Alex") else it }
        runBlocking { session.planning.saveSharedBill(FIRST, bill.copy(members = renamed)) }
        answer.complete(Unit)

        composeTestRule.waitUntil(30_000) { reports == 1 }
        runBlocking {
            val saved = checkNotNull(session.planning.planningStore(FIRST)).sharedBills().first().single()
            assertEquals(listOf(false, true), saved.members.map { it.ruleCreated })
        }
    }

    @Test
    fun rulesAreNotAskedForAgainFromACardOpenedWhileTheyAreMade() {
        signInWithTheBill()
        var here by mutableStateOf(true)
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                if (here) TaggingRulesCard(state, session, bill, {}, {})
            }
        }
        val answer = CompletableDeferred<Unit>()
        server.hold = answer
        composeTestRule.onNodeWithText("Create tagging rules").performClick()
        composeTestRule.waitUntil(30_000) { server.held.isCompleted }

        composeTestRule.runOnIdle { here = false }
        composeTestRule.waitForIdle()
        composeTestRule.runOnIdle { here = true }

        composeTestRule.onNodeWithText("Create tagging rules").assertIsNotEnabled()
        answer.complete(Unit)

        // The work runs on to its end here, as tearing the test down can't end it on the blocked main thread.
        composeTestRule.waitUntil(30_000) {
            runBlocking {
                val saved = checkNotNull(session.planning.planningStore(FIRST)).sharedBills().first().single()
                saved.members.all { it.ruleCreated }
            }
        }
        composeTestRule.waitForIdle()
    }

    @Test
    fun aSwitchSentAsItsPageIsLeftIsStillSaved() {
        signInWithTheBill()
        var here by mutableStateOf(true)
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                if (here) BudgetCategoryLearning(true, state, session)
            }
        }
        val answer = CompletableDeferred<Unit>()
        server.hold = answer

        composeTestRule.onNodeWithText("Learn categories", substring = true).performClick()
        composeTestRule.waitUntil(30_000) { server.held.isCompleted }
        composeTestRule.runOnIdle { here = false }
        composeTestRule.waitForIdle()
        answer.complete(Unit)

        composeTestRule.waitUntil(30_000) { session.learning.enabledForBudget(FIRST) == false }
    }

    @Test
    fun rulesAndTheirBillStayInTheBudgetTheyWereAskedFor() {
        signInWithTheBill()
        var reports = 0
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                TaggingRulesCard(state, session, bill, { reports++ }, {})
            }
        }
        val answer = CompletableDeferred<Unit>()
        server.hold = answer

        composeTestRule.onNodeWithText("Create tagging rules").performClick()
        composeTestRule.waitUntil(30_000) { server.held.isCompleted }
        composeTestRule.runOnIdle { state.selectedBudgetId = OTHER }
        answer.complete(Unit)

        composeTestRule.waitUntil(30_000) { reports == 1 }
        runBlocking {
            val saved = checkNotNull(session.planning.planningStore(FIRST)).sharedBills().first().single()
            assertTrue(saved.members.all { it.ruleCreated })
            assertNull(
                session.planning
                    .planningStore(OTHER)
                    ?.sharedBills()
                    ?.first()
                    ?.firstOrNull(),
            )
        }
    }
}
