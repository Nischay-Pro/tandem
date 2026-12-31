package app.tandemforactual.ui.feature.sync

import androidx.compose.runtime.Composable
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.planning.DebtTerms
import app.tandemforactual.data.planning.SavingsGoal
import app.tandemforactual.data.planning.debtTerms
import app.tandemforactual.data.planning.savingsGoals
import app.tandemforactual.ui.BUDGET
import app.tandemforactual.ui.TestDatabases
import app.tandemforactual.ui.core.format.asUiText
import app.tandemforactual.ui.core.format.named
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.planning.savePlanningWithUndo
import app.tandemforactual.ui.core.session.transactions.undoNoticeActionLabel
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.PlanningSyncStatus
import app.tandemforactual.ui.core.ui.saveDebtTermsWithUndo
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.planning_change_redone
import app.tandemforactual.ui.generated.resources.planning_change_undone
import app.tandemforactual.ui.generated.resources.planning_debt_saved
import app.tandemforactual.ui.generated.resources.session_redo
import app.tandemforactual.ui.generated.resources.session_undo
import app.tandemforactual.ui.generated.resources.sync_history_undo_done
import app.tandemforactual.ui.generated.resources.sync_history_undo_gone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ExtensionChangesTest {
    @get:Rule(order = 0)
    val databases = TestDatabases()

    @get:Rule(order = 1)
    val composeTestRule = createComposeRule()

    private val database = databases.open()
    private var now = 1_000L
    private val session = TandemMobileSession(TandemApiClient(), database, { now })
    private val observing = databases.scope()
    private val state = AppState().apply { selectedBudgetId = BUDGET }
    private val navigation =
        AppNavigation(open = {}, reset = {}, replaceTop = {}, newTransaction = {}, selectTab = {}, back = {}, backToList = {})
    private val house = SavingsGoal("g", "House", 1_000_000, "EUR")

    private fun show(content: @Composable () -> Unit) {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) { content() }
        }
    }

    private fun save(goal: SavingsGoal) = runBlocking { session.planning.saveSavingsGoal(BUDGET, goal) }

    private fun target() =
        runBlocking {
            session.planning
                .planningStore(BUDGET)!!
                .savingsGoals()
                .first()
                .single()
                .targetMinor
        }

    private fun waitForText(text: String) =
        composeTestRule.waitUntil(5_000) {
            composeTestRule.onAllNodes(hasText(text, substring = true)).fetchSemanticsNodes().isNotEmpty()
        }

    /** Loading ends by putting this card above the rows, which moves them from under a tap aimed before it. */
    private fun awaitLoaded() = waitForText("Couldn’t read the change history")

    @Test
    fun changeHistoryListsPlanningChangesWithTheExtensionLabel() {
        save(house)
        now = 60_000
        save(house.copy(targetMinor = 1_200_000))
        show { ChangeHistoryScreen(state, session) }

        waitForText("Savings goal ‘House’ target changed from")
        composeTestRule.onNodeWithText("Added savings goal House").assertExists()
        assertEquals(2, composeTestRule.onAllNodesWithContentDescription("Tandem extension change").fetchSemanticsNodes().size)
    }

    @Test
    fun aPlanningChangeIsUndoneAndRedoneFromChangeHistory() {
        save(house)
        now = 60_000
        save(house.copy(targetMinor = 1_200_000))
        show { ChangeHistoryScreen(state, session) }

        waitForText("Savings goal ‘House’ target changed from")
        awaitLoaded()
        composeTestRule.onNode(hasText("Savings goal ‘House’ target changed from", substring = true)).performClick()
        composeTestRule.onNodeWithText("Undo this change").performScrollTo().performClick()
        now = 120_000
        composeTestRule.onNodeWithText("Undo").performClick()
        composeTestRule.waitUntil(5_000) { target() == 1_000_000L }
        composeTestRule.waitUntil(5_000) { session.transactions.undoNotice?.message == uiText(Res.string.sync_history_undo_done) }
        // An undone row is read as one sentence, so it is found by that rather than by its texts.
        composeTestRule.waitUntil(5_000) {
            composeTestRule.onAllNodes(hasContentDescription(". Undone. ", substring = true)).fetchSemanticsNodes().size == 1
        }

        composeTestRule.waitUntil(5_000) {
            composeTestRule.onAllNodes(hasText("target changed from", substring = true)).fetchSemanticsNodes().size == 1
        }
        awaitLoaded()
        composeTestRule.onAllNodes(hasText("target changed from", substring = true))[0].performClick()
        composeTestRule.onNodeWithText("Undo this change").performScrollTo().performClick()
        now = 180_000
        composeTestRule.onNodeWithText("Undo").performClick()
        composeTestRule.waitUntil(5_000) { target() == 1_200_000L }
    }

    @Test
    fun aPlanningSaveIsUndoneAndRedoneFromTheNotice() =
        runBlocking {
            save(house)
            now = 60_000
            assertTrue(
                session.savePlanningWithUndo(BUDGET, "Savings goal House saved".asUiText()) {
                    session.planning.saveSavingsGoal(BUDGET, house.copy(targetMinor = 1_200_000))
                    true
                },
            )
            val saved = session.transactions.undoNotice!!
            assertEquals(uiText(Res.string.session_undo), undoNoticeActionLabel(saved))

            now = 120_000
            saved.undo!!.invoke()
            assertEquals(1_000_000L, target())
            val undone = session.transactions.undoNotice!!
            assertEquals(uiText(Res.string.planning_change_undone), undone.message)
            assertEquals(uiText(Res.string.session_redo), undoNoticeActionLabel(undone))

            now = 180_000
            undone.undo!!.invoke()
            assertEquals(1_200_000L, target())
            val redone = session.transactions.undoNotice!!
            assertEquals(uiText(Res.string.planning_change_redone), redone.message)
            assertEquals(uiText(Res.string.session_undo), undoNoticeActionLabel(redone))
            assertEquals(
                4,
                session.planning
                    .planningStore(BUDGET)!!
                    .history(50)
                    .changes.size,
            )
        }

    @Test
    fun undoingAChangeToADeletedPrivateGoalSaysItCantAndListsTheDeletion() {
        val goal = house.copy(shared = false)
        save(goal)
        now = 60_000
        save(goal.copy(targetMinor = 1_200_000))
        now = 120_000
        runBlocking { session.planning.deleteSavingsGoal(BUDGET, goal.id) }
        show { ChangeHistoryScreen(state, session) }

        waitForText("Deleted savings goal House")
        awaitLoaded()
        composeTestRule.onNode(hasText("Savings goal target changed from", substring = true)).performClick()
        composeTestRule.onNodeWithText("Undo this change").performScrollTo().performClick()
        composeTestRule.onNode(hasText("on this device only", substring = true)).assertExists()
        composeTestRule.onNodeWithText("Undo").performClick()

        composeTestRule.waitUntil(5_000) { session.transactions.undoNotice?.message == uiText(Res.string.sync_history_undo_gone) }
        composeTestRule.onAllNodes(hasText("Undone", substring = true)).assertCountEquals(0)
        composeTestRule.onAllNodes(hasContentDescription("Undone", substring = true)).assertCountEquals(0)
    }

    @Test
    fun savingDebtDetailsOffersUndo() =
        runBlocking {
            session.saveDebtTermsWithUndo(BUDGET, DebtTerms("d", "card", aprBasisPoints = 1_999), "Rewards credit card")
            val saved = session.transactions.undoNotice!!
            assertEquals(uiText(Res.string.planning_debt_saved, named("Rewards credit card")), saved.message)

            now = 60_000
            saved.undo!!.invoke()
            assertEquals(
                emptyList(),
                session.planning
                    .planningStore(BUDGET)!!
                    .debtTerms()
                    .first(),
            )
        }

    @Test
    fun aPendingPlanningChangeShowsInPendingChangesWithTheExtensionLabel() {
        with(session.planning) { observing.observe(BUDGET) }
        session.planning.syncStatus = PlanningSyncStatus.WAITING
        save(house)
        runBlocking { withTimeout(5_000) { while (session.planning.pendingChanges.isEmpty()) delay(10) } }
        show { PendingChangesScreen(state, session, navigation, emptyList(), null, emptyList(), null) }

        waitForText("Savings goal · ")
        composeTestRule.onNodeWithText("House").assertExists()
        composeTestRule.onNodeWithText("Tandem extension").assertExists()
        assertEquals(1, composeTestRule.onAllNodesWithContentDescription("Tandem extension change").fetchSemanticsNodes().size)
        assertEquals(1, syncWaiting())
    }

    private fun syncWaiting(): Int {
        var count = -1
        composeTestRule.runOnIdle { count = syncCenterWork(state, session).waitingCount }
        return count
    }
}
