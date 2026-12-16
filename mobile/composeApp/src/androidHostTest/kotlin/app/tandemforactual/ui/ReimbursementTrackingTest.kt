package app.tandemforactual.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.planning.Reimbursement
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.setReadOnlyMode
import app.tandemforactual.ui.core.session.stopWork
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.ui.ReimbursementCard
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.reimbursement_marked_received
import app.tandemforactual.ui.generated.resources.reimbursement_removed
import app.tandemforactual.ui.generated.resources.reimbursement_tracked
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ReimbursementTrackingTest {
    @get:Rule(order = 0)
    val databases = TestDatabases()

    @get:Rule(order = 1)
    val composeTestRule = createComposeRule()

    private val database = databases.open()
    private val session = TandemMobileSession(TandemApiClient(), database, { 1_000L })
    private val state =
        AppState().apply {
            selectedBudgetId = BUDGET
            selectedTransactionRecordId = "t1"
            selectedTransactionAmountMinor = -2_399
            transactionPayee = "Online Marketplace"
            transactionDate = "2026-12-01"
        }
    private val opened = mutableListOf<AppRoute>()
    private val navigation =
        AppNavigation(open = { opened += it }, reset = {}, replaceTop = {}, newTransaction = {}, selectTab = {}, back = {}, backToList = {})
    private val tracked = Reimbursement("t1", 2_399, "Work", "Online Marketplace", "2026-12-01")

    private var shown by mutableStateOf(true)

    @After
    fun stopSessionWork() = runBlocking { session.stopWork() }

    private fun only() = session.planning.reimbursements.singleOrNull()

    private fun show() {
        with(session.planning) { databases.scope().observe(BUDGET) }
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                if (shown) ReimbursementCard(state, session, navigation)
            }
        }
    }

    private fun trackFromTheCard() {
        composeTestRule.onNodeWithText("Expect a reimbursement").performClick()
        composeTestRule.onAllNodes(hasSetTextAction())[0].performTextReplacement("Work")
        composeTestRule.onNodeWithText("Track it").performClick()
    }

    @Test
    fun trackingAPurchaseSavesItShowsItOnThePurchaseAndOffersUndo() {
        show()
        trackFromTheCard()

        composeTestRule.waitUntil(5_000) { session.planning.reimbursements == listOf(tracked) }
        composeTestRule.onNodeWithText("Reimbursement pending").assertExists()
        composeTestRule.onNodeWithText("Mark paid back").assertExists()
        val notice = assertNotNull(session.transactions.undoNotice)
        assertEquals(uiText(Res.string.reimbursement_tracked, "Online Marketplace"), notice.message)

        composeTestRule.onNodeWithText("See all reimbursements").performClick()
        assertEquals(listOf(AppRoute.REIMBURSEMENTS), opened)

        runBlocking { notice.undo!!.invoke() }
        composeTestRule.waitUntil(5_000) { session.planning.reimbursements.isEmpty() }
    }

    @Test
    fun trackingFinishesWhenThePurchaseClosesRightAway() {
        show()
        trackFromTheCard()
        shown = false

        composeTestRule.waitUntil(5_000) { session.planning.reimbursements == listOf(tracked) }
        assertNotNull(session.transactions.undoNotice)
    }

    @Test
    fun aTrackedPurchaseCanBeEditedMarkedPaidBackAndRemovedWithUndo() {
        runBlocking { session.planning.saveReimbursement(BUDGET, tracked) }
        show()
        composeTestRule.waitUntil(5_000) { session.planning.reimbursements.isNotEmpty() }

        composeTestRule.onNodeWithText("Reimbursement pending").performClick()
        composeTestRule.onAllNodes(hasSetTextAction())[0].performTextReplacement("Sam")
        composeTestRule.onNodeWithText("Save").performClick()
        composeTestRule.waitUntil(5_000) { only()?.from == "Sam" }

        composeTestRule.onNodeWithText("Mark paid back").performClick()
        composeTestRule.waitUntil(5_000) { only()?.received == true }
        assertEquals(uiText(Res.string.reimbursement_marked_received, "Online Marketplace"), session.transactions.undoNotice?.message)
        composeTestRule.onNodeWithText("Mark still owed").performClick()
        composeTestRule.waitUntil(5_000) { only()?.received == false }

        composeTestRule.onNodeWithText("Reimbursement pending").performClick()
        composeTestRule.onNodeWithText("Stop tracking").performClick()
        composeTestRule.waitUntil(5_000) { session.planning.reimbursements.isEmpty() }
        composeTestRule.onNodeWithText("Expect a reimbursement").assertExists()
        val notice = assertNotNull(session.transactions.undoNotice)
        assertEquals(uiText(Res.string.reimbursement_removed, "Online Marketplace"), notice.message)
        runBlocking { notice.undo!!.invoke() }
        composeTestRule.waitUntil(5_000) { only()?.from == "Sam" }
    }

    @Test
    fun readOnlyModeRefusesTrackingThroughTheWriteGuard() {
        session.setReadOnlyMode(true)
        show()
        trackFromTheCard()

        composeTestRule.waitUntil(5_000) { session.transactions.undoNotice != null }
        assertEquals(emptyList(), runBlocking { session.planning.backupRecords(BUDGET) })
        assertEquals(emptyList(), session.planning.reimbursements)
    }

    @Test
    fun readOnlyModeDisablesTheCardActions() {
        state.lockEditing = true
        runBlocking { session.planning.saveReimbursement(BUDGET, tracked) }
        show()
        composeTestRule.waitUntil(5_000) { session.planning.reimbursements.isNotEmpty() }

        composeTestRule.onNodeWithText("Reimbursement pending").performClick()
        composeTestRule.onNodeWithText("Save").assertIsNotEnabled()
        composeTestRule.onNodeWithText("Stop tracking").assertIsNotEnabled()
    }

    @Test
    fun aTrackedReimbursementSurvivesARelaunch() {
        assertTrue(runBlocking { session.planning.saveReimbursement(BUDGET, tracked) })
        val relaunched = TandemMobileSession(TandemApiClient(), database, { 2_000L })
        relaunched.planning.keyring = session.planning.keyring
        with(relaunched.planning) { databases.scope().observe(BUDGET) }
        runBlocking { withTimeout(5_000) { while (relaunched.planning.reimbursements != listOf(tracked)) delay(10) } }
    }

    private companion object {
        const val BUDGET = "b1"
    }
}
