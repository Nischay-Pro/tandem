@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.schedules

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.api.client.restoreStoredSession
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.beginBudgetMutation
import app.tandemforactual.ui.awaitWithMainLooper
import app.tandemforactual.ui.core.IS_OPERATOR
import app.tandemforactual.ui.core.LOCAL_PAYEE_ID_PREFIX
import app.tandemforactual.ui.core.OPERATION_REJECTED_ERROR_CODE
import app.tandemforactual.ui.core.session.HttpStatus
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.budget.createBudgetPayee
import app.tandemforactual.ui.core.session.budget.settleAfterSend
import app.tandemforactual.ui.core.session.feedback.BudgetActionOutcome
import app.tandemforactual.ui.core.session.newDatabase
import app.tandemforactual.ui.core.session.schedules.schedulePayeeId
import app.tandemforactual.ui.core.session.seedOwnedBudget
import app.tandemforactual.ui.core.session.signedOutSession
import app.tandemforactual.ui.core.session.stopWork
import app.tandemforactual.ui.core.session.storedSession
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.record
import app.tandemforactual.ui.core.state.recordName
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.feature.schedules.components.ScheduleDraftProblem
import app.tandemforactual.ui.feature.schedules.components.ScheduleDraftValues
import app.tandemforactual.ui.feature.schedules.components.ScheduleEditDraft
import app.tandemforactual.ui.feature.schedules.components.ScheduleFormActions
import app.tandemforactual.ui.feature.schedules.components.ScheduleFormOptions
import app.tandemforactual.ui.feature.schedules.components.ScheduleSelectionState
import app.tandemforactual.ui.feature.schedules.components.rememberScheduleFormSlots
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h2000dp")
class ScheduleFormPayeeTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val database: TandemDatabase = newDatabase()
    private var saved = 0

    @After
    fun closeDatabase() = database.close()

    @Test
    fun anUnknownPayeeIsAddedFromThePickerAndTheFormSavesWithIt() {
        runBlocking { seedOwnedBudget(database, emptyList()) }
        val session = signedOutSession(database)
        val state = AppState().apply { selectedBudgetId = "budget-1" }
        val draft = ScheduleEditDraft(ScheduleDraftValues(date = "2026-03-01", amountRule = IS_OPERATOR))
        var payees by mutableStateOf(listOf("p1" to "Landlord"))
        composeTestRule.setContent { Form(state, session, draft, payees) }
        composeTestRule.onNodeWithContentDescription("Payee", substring = true).performSemanticsAction(SemanticsActions.OnClick)
        composeTestRule.onNodeWithText("Find payee").performTextInput("Gym")
        composeTestRule.onNodeWithText("Add Gym").performSemanticsAction(SemanticsActions.OnClick)
        composeTestRule.waitUntil(5_000) { draft.payeeIdDraft.isNotEmpty() }
        assertTrue(draft.payeeIdDraft.startsWith(LOCAL_PAYEE_ID_PREFIX), draft.payeeIdDraft)
        // Actual creates the payee, and the budget's records then list it under its real id.
        payees = payees + ("server-1" to "Gym")
        composeTestRule
            .onNodeWithContentDescription("Payee", substring = true)
            .assert(hasContentDescription("Gym", substring = true))
        composeTestRule.onNodeWithContentDescription("Save schedule").performClick()
        assertEquals(1, saved)
        session.payeeRecords = listOf(record("payee", "server-1", "Gym", "{}"))
        save(session, state, draft)
        composeTestRule.awaitWithMainLooper { session.schedules.pendingScheduleActions.isNotEmpty() }
        assertEquals(
            "server-1",
            session.schedules.pendingScheduleActions
                .single()
                .schedulePayeeId(),
        )
    }

    @Test
    fun aPayeeActualRefusesIsAskedForAgainAndEndsTheScheduleWaitingForIt() {
        runBlocking { seedOwnedBudget(database, emptyList()) }
        val client = TandemApiClient()
        val session = TandemMobileSession(client, database, { 1_000L })
        val state = AppState().apply { selectedBudgetId = "budget-1" }
        val draft = ScheduleEditDraft(ScheduleDraftValues(date = "2026-03-01", amountRule = IS_OPERATOR))
        val payeeId = checkNotNull(runBlocking { session.budgetEdits.createBudgetPayee("budget-1", "Gym", null) })
        draft.payeeIdDraft = payeeId
        composeTestRule.setContent {
            val payees = session.payeeRecords.map { it.recordId to it.recordName().orEmpty() }
            Form(state, session, draft, payees)
        }
        save(session, state, draft)
        composeTestRule.awaitWithMainLooper { session.schedules.pendingScheduleActions.isNotEmpty() }

        finishOffTheMainThread {
            client.restoreStoredSession(storedSession("https://home.example.test", "principal-old"))
            session.isServerReachable = true
            val create =
                session.budgetQueue.budgetReorderQueue.moves
                    .single()
            LocalBudgetRepository(database) { 1_000L }.beginBudgetMutation(create.operationId)
            val refused = BudgetActionOutcome(false, false, HttpStatus.UNPROCESSABLE_CONTENT, OPERATION_REJECTED_ERROR_CODE)
            session.budgetQueue.settleAfterSend(create, false, false, refused, null, null, null, null)
        }

        assertEquals(
            "rejected",
            session.schedules.pendingScheduleActions
                .single()
                .status,
        )
        composeTestRule
            .onNodeWithContentDescription("Payee", substring = true)
            .assert(hasContentDescription("Choose payee", substring = true))
        draft.payeeIdDraft = payeeId
        save(session, state, draft)
        composeTestRule.waitForIdle()
        assertEquals(ScheduleDraftProblem.PAYEE_MISSING, draft.editError)
        assertEquals(1, session.schedules.pendingScheduleActions.size)
        finishOffTheMainThread { session.stopWork() }
    }

    /** Runs [work] as the session would, leaving the main thread free for what it hands there. */
    private fun finishOffTheMainThread(work: suspend () -> Unit) {
        val job = CoroutineScope(Dispatchers.Default).async { work() }
        composeTestRule.awaitWithMainLooper { job.isCompleted }
        runBlocking { job.await() }
    }

    private fun save(
        session: TandemMobileSession,
        state: AppState,
        draft: ScheduleEditDraft,
    ) {
        draft.accountIdDraft = "checking"
        draft.amountDraft = "10"
        composeTestRule.runOnIdle { saveNewSchedule(state, session, MainScope(), draft, ScheduleSelectionState()) }
    }

    @Composable
    private fun Form(
        state: AppState,
        session: TandemMobileSession,
        draft: ScheduleEditDraft,
        payees: List<Pair<String, String>>,
    ) {
        TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
            val form =
                rememberScheduleFormSlots(
                    state,
                    session,
                    draft,
                    ScheduleFormOptions(emptyList(), payees, emptyList()),
                    ScheduleFormActions("Save schedule") { saved += 1 },
                )
            form.provide {
                Column {
                    Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) { form.body() }
                    form.footer {}
                }
            }
        }
    }
}
