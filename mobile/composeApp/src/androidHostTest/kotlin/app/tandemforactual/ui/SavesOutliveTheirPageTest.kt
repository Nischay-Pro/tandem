package app.tandemforactual.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.room3.immediateTransaction
import androidx.room3.useWriterConnection
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.planning.AccountKind
import app.tandemforactual.data.store.BudgetDisplaySettings
import app.tandemforactual.data.store.noteBudgetErasure
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.finishing
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveAccountSummary
import app.tandemforactual.ui.design.templates.PageColumn
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.feature.accounts.AccountForeignFeeSection
import app.tandemforactual.ui.feature.budget.WhatCountsSections
import app.tandemforactual.ui.feature.household.HouseholdSetupScreen
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_change_save_failed
import java.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val BUDGET = "budget-1"

/** A planning save that is still waiting for the database finishes though its page was left. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp")
class SavesOutliveTheirPageTest {
    @get:Rule(order = 0)
    val databases = TestDatabases()

    @get:Rule(order = 1)
    val composeTestRule = createComposeRule()

    private val database = databases.open()
    private val session = databases.track(TandemMobileSession(TandemApiClient(), database, { 1_000L }))
    private val release = CompletableDeferred<Unit>()
    private var here by mutableStateOf(true)
    private var backs = 0
    private val state =
        AppState().apply {
            selectedBudgetId = BUDGET
            budgetDisplaySettings = BudgetDisplaySettings("USD", "$", 2, "comma-dot", false, null, false)
        }
    private val navigation =
        AppNavigation(open = {}, reset = {}, replaceTop = {}, newTransaction = {}, selectTab = {}, back = { backs++ }, backToList = {})

    init {
        with(session.planning) { databases.scope().observe(BUDGET) }
    }

    @Test
    fun aSwitchTurnedOffJustBeforeLeavingIsSaved() {
        show { PageColumn { WhatCountsSections(state, session) } }
        composeTestRule.waitForIdle()
        holdTheDatabase()

        composeTestRule.onNodeWithText("Crypto").performScrollTo().performClick()
        leaveAndLetTheSaveGoOn()

        composeTestRule.waitUntil(5_000) { !session.planning.countingOptions.cryptoInNetWorth }
    }

    @Test
    fun aSaveThatOffersUndoFinishesAfterLeaving() {
        val card = LiveAccountSummary("visa", "Travel card", -12_000L, AccountKind.CREDIT_CARD, offBudget = false)
        show { AccountForeignFeeSection(card, null, null, state, session) }
        composeTestRule.onNodeWithText("Fee and how it’s recorded").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.pressNumber("Percent of each purchase", "2.5")
        holdTheDatabase()

        composeTestRule.onNodeWithText("Save fee").performClick()
        leaveAndLetTheSaveGoOn()

        composeTestRule.waitUntil(5_000) { session.transactions.undoNotice != null }
        composeTestRule.waitUntil(5_000) {
            session.planning.foreignTransactionFees["visa"]?.percentBasisPoints == 250
        }
    }

    @Test
    fun aFormSavedJustBeforeLeavingIsKeptAndDoesNotNavigateAgain() {
        show { HouseholdSetupScreen(state, session, navigation, emptyList(), emptyList()) }
        composeTestRule.onAllNodes(hasSetTextAction())[0].performTextReplacement("Alex")
        composeTestRule.waitForIdle()
        holdTheDatabase()

        composeTestRule.onNodeWithText("Save").performScrollTo().performClick()
        leaveAndLetTheSaveGoOn()

        composeTestRule.waitUntil(5_000) {
            session.planning.household
                ?.people
                ?.first()
                ?.name == "Alex"
        }
        composeTestRule.runOnIdle { assertEquals(0, backs) }
    }

    @Test
    fun anEraseEndsAWaitingSaveSoNothingIsWrittenBack() {
        val waiting = CompletableDeferred<Unit>()
        val asked =
            databases.scope().launch {
                session.finishing(BUDGET) {
                    waiting.complete(Unit)
                    release.await()
                    true
                }
            }
        runBlocking { waiting.await() }

        noteBudgetErasure()

        val ended = runBlocking { withTimeoutOrNull(5_000) { asked.join() } }
        release.complete(Unit)
        assertNotNull(ended, "the save was still waiting to write")
    }

    @Test
    fun aSaveRefusedAfterLeavingSaysSo() = failsAfterLeaving { false }

    @Test
    fun aSaveThatThrowsAfterLeavingSaysSo() = failsAfterLeaving { throw IOException("The device couldn't write") }

    private fun failsAfterLeaving(outcome: () -> Boolean) {
        val waiting = CompletableDeferred<Unit>()
        val asked =
            databases.scope().launch {
                session.finishing(BUDGET) {
                    waiting.complete(Unit)
                    release.await()
                    outcome()
                }
            }
        runBlocking {
            waiting.await()
            asked.cancelAndJoin()
        }

        release.complete(Unit)

        composeTestRule.waitUntil(5_000) { session.transactions.undoNotice != null }
        assertEquals(uiText(Res.string.session_change_save_failed), session.transactions.undoNotice?.message)
    }

    private fun show(content: @Composable () -> Unit) {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                if (here) content()
            }
        }
    }

    /** Takes the only connection, as a long sync does, so the next save has to wait. */
    private fun holdTheDatabase() {
        val held = CompletableDeferred<Unit>()
        databases.scope().launch {
            database.useWriterConnection { connection ->
                connection.immediateTransaction {
                    held.complete(Unit)
                    release.await()
                }
            }
        }
        runBlocking { held.await() }
    }

    private fun leaveAndLetTheSaveGoOn() {
        composeTestRule.waitForIdle()
        here = false
        composeTestRule.waitForIdle()
        release.complete(Unit)
    }
}
