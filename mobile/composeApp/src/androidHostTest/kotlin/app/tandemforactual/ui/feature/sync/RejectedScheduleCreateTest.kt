package app.tandemforactual.ui.feature.sync

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.api.client.restoreStoredSession
import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.beginBudgetMutation
import app.tandemforactual.ui.awaitWithMainLooper
import app.tandemforactual.ui.core.INVALID_REQUEST_ERROR_CODE
import app.tandemforactual.ui.core.IS_BETWEEN_OPERATOR
import app.tandemforactual.ui.core.IS_OPERATOR
import app.tandemforactual.ui.core.OPERATION_REJECTED_ERROR_CODE
import app.tandemforactual.ui.core.REJECTED_STATUS
import app.tandemforactual.ui.core.session.HttpStatus
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.budget.createBudgetPayee
import app.tandemforactual.ui.core.session.budget.settleAfterSend
import app.tandemforactual.ui.core.session.feedback.BudgetActionOutcome
import app.tandemforactual.ui.core.session.newDatabase
import app.tandemforactual.ui.core.session.seedOwnedBudget
import app.tandemforactual.ui.core.session.signedOutSession
import app.tandemforactual.ui.core.session.stopWork
import app.tandemforactual.ui.core.session.storedSession
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveScheduleSummary
import app.tandemforactual.ui.core.state.formatLiveDate
import app.tandemforactual.ui.core.state.maskedCurrency
import app.tandemforactual.ui.core.state.record
import app.tandemforactual.ui.core.ui.LocalMaskNames
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.feature.schedules.components.ScheduleDraftValues
import app.tandemforactual.ui.feature.schedules.components.ScheduleEditDraft
import app.tandemforactual.ui.feature.schedules.components.ScheduleSelectionState
import app.tandemforactual.ui.feature.schedules.saveNewSchedule
import app.tandemforactual.ui.feature.schedules.saveScheduleEdit
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

private const val NAME = "Weekly bread"
private const val DATE = "2027-01-08"

/** A schedule that couldn't be sent is nowhere but in the saved change, so its entry shows what was typed. */
@RunWith(RobolectricTestRunner::class)
class RejectedScheduleCreateTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val database: TandemDatabase = newDatabase()
    private val state = AppState().apply { selectedBudgetId = "budget-1" }
    private var content by mutableStateOf<Entry?>(null)
    private var inList by mutableStateOf(true)
    private var started = false

    private class Entry(
        val session: TandemMobileSession,
        val operation: OutboxOperationEntity,
        val maskNames: Boolean,
    )

    @After
    fun closeDatabase() = database.close()

    @Test
    fun aRefusedNewScheduleShowsItsNamePayeeAmountAndDate() {
        show(created(draft()))
        inListAndDetail {
            assertShown(NAME)
            assertShown("Corner Bakery · ${state.maskedCurrency(-4200)} · ${formatLiveDate(DATE)}")
        }
    }

    @Test
    fun aRepeatingRangeForAPayeeActualDoesNotHaveShowsBothAmountsAndItsStart() {
        show(created(draft(payeeId = "gone", rule = IS_BETWEEN_OPERATOR, frequency = "monthly")))
        val amounts = "${state.maskedCurrency(-5100)} – ${state.maskedCurrency(-4200)}"
        inListAndDetail {
            assertShown("New payee · $amounts · ${formatLiveDate(DATE)}")
            assertHidden("gone")
        }
    }

    @Test
    fun aRefusedEditShowsTheNameTypedForAScheduleActualNoLongerHas() {
        val session = session()
        val schedule =
            LiveScheduleSummary("schedule-1", "Bread", DATE, "\"$DATE\"", "checking", "Checking", "bakery", -4200, null, "is", false)
        composeTestRule.runOnIdle {
            saveScheduleEdit(state, session, MainScope(), draft(), null, schedule, ScheduleSelectionState())
        }
        show(queuedBy(session))
        inListAndDetail {
            assertShown(NAME)
            assertShown("Corner Bakery")
        }
    }

    @Test
    fun aNewPayeeActualRefusedKeepsTheNameThatWasTyped() {
        runBlocking { seedOwnedBudget(database, emptyList()) }
        val client = TandemApiClient()
        val session = TandemMobileSession(client, database, { 1_000L })
        val payeeId = checkNotNull(runBlocking { session.budgetEdits.createBudgetPayee("budget-1", "Hillside Dairy", null) })
        composeTestRule.runOnIdle {
            saveNewSchedule(state, session, MainScope(), draft(payeeId = payeeId), ScheduleSelectionState())
        }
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
        val operation = session.schedules.pendingScheduleActions.single()
        assertEquals(REJECTED_STATUS, operation.status)
        show(Entry(session, operation, maskNames = false))
        inListAndDetail { assertShown("Hillside Dairy · ${state.maskedCurrency(-4200)}") }
        finishOffTheMainThread { session.stopWork() }
    }

    @Test
    fun hiddenNamesStayHiddenInARefusedNewSchedule() {
        show(created(draft(), maskNames = true))
        inListAndDetail {
            assertHidden(NAME)
            assertHidden("Corner Bakery")
        }
    }

    @Test
    fun hiddenAmountsStayHiddenInARefusedNewSchedule() {
        state.privacyModeEnabled = true
        show(created(draft()))
        inListAndDetail {
            assertShown("Corner Bakery")
            assertHidden("42.00")
        }
    }

    private fun draft(
        payeeId: String = "bakery",
        rule: String = IS_OPERATOR,
        frequency: String = "once",
    ) = ScheduleEditDraft(
        ScheduleDraftValues(
            name = NAME,
            amount = "42",
            amountMax = "51",
            amountRule = rule,
            accountId = "checking",
            payeeId = payeeId,
            date = DATE,
            frequency = frequency,
        ),
    )

    private fun session(): TandemMobileSession {
        runBlocking { seedOwnedBudget(database, emptyList()) }
        return signedOutSession(database).apply { payeeRecords = listOf(record("payee", "bakery", "Corner Bakery")) }
    }

    private fun created(
        draft: ScheduleEditDraft,
        maskNames: Boolean = false,
    ): Entry {
        val session = session()
        composeTestRule.runOnIdle { saveNewSchedule(state, session, MainScope(), draft, ScheduleSelectionState()) }
        return queuedBy(session, maskNames)
    }

    /** What the app's own save queued, as it waits once Actual has refused it. */
    private fun queuedBy(
        session: TandemMobileSession,
        maskNames: Boolean = false,
    ): Entry {
        composeTestRule.awaitWithMainLooper { session.schedules.pendingScheduleActions.isNotEmpty() }
        val queued = session.schedules.pendingScheduleActions.single()
        return Entry(session, queued.copy(status = REJECTED_STATUS, lastErrorCode = INVALID_REQUEST_ERROR_CODE), maskNames)
    }

    private fun finishOffTheMainThread(work: suspend () -> Unit) {
        val job = CoroutineScope(Dispatchers.Default).async { work() }
        composeTestRule.awaitWithMainLooper { job.isCompleted }
        runBlocking { job.await() }
    }

    private fun show(entry: Entry) {
        content = entry
        if (started) return
        started = true
        val navigation =
            AppNavigation(open = {}, reset = {}, replaceTop = {}, newTransaction = {}, selectTab = {}, back = {}, backToList = {})
        composeTestRule.setContent {
            val shown = content ?: return@setContent
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                CompositionLocalProvider(LocalMaskNames provides shown.maskNames) {
                    if (inList) {
                        val work =
                            SyncCenterWork(
                                emptyList(),
                                emptyList(),
                                emptyList(),
                                emptyList(),
                                listOf(shown.operation),
                                emptyList(),
                                emptyList(),
                            )
                        SyncNeedsReviewSection(work, 1, state, shown.session, navigation, emptyList(), null, emptyList())
                    } else {
                        ScheduleChangeReviewScreen(shown.operation, state, shown.session, navigation, {})
                    }
                }
            }
        }
    }

    private fun inListAndDetail(check: () -> Unit) {
        check()
        inList = false
        composeTestRule.waitForIdle()
        check()
    }

    private fun assertShown(text: String) =
        assertTrue(
            composeTestRule.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty(),
            "$text not shown ${where()}",
        )

    private fun assertHidden(text: String) =
        assertTrue(
            composeTestRule.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isEmpty(),
            "$text shown ${where()}",
        )

    private fun where() = if (inList) "in the list" else "in the detail"
}
