package app.tandemforactual.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.actual.CHANGED_ON_ANOTHER_DEVICE
import app.tandemforactual.data.planning.RetirementProfile
import app.tandemforactual.data.regions.global.retirement.MaritalStatus
import app.tandemforactual.data.regions.us.retirement.k401.K401
import app.tandemforactual.data.store.AppPreferencesStore
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.markScheduleActionRejected
import app.tandemforactual.data.store.readScheduleActionQueue
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.seedCachedBudget
import app.tandemforactual.ui.core.session.waitsForNewerChoice
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveScheduleSummary
import app.tandemforactual.ui.core.state.OccurrenceStatus
import app.tandemforactual.ui.core.state.ScheduledOccurrence
import app.tandemforactual.ui.core.ui.ScheduledOccurrencesCard
import app.tandemforactual.ui.core.ui.postScheduleWithUndo
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.feature.retirement.RetirementScreen
import app.tandemforactual.ui.feature.schedules.UpcomingSchedulesScreen
import app.tandemforactual.ui.feature.sync.NewerScheduleChangeScreen
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.retirement_clear_done
import kotlin.test.assertEquals
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Actions whose own page or card goes away once they take effect still finish, and still offer Undo. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PlanningAndScheduleActionsOutliveTheirScreenTest {
    @get:Rule(order = 0)
    val databases = TestDatabases()

    @get:Rule(order = 1)
    val composeTestRule = createComposeRule()

    private val database = databases.open()
    private val repository = LocalBudgetRepository(database) { 1_000L }
    private val session = databases.track(TandemMobileSession(TandemApiClient(), database, { 1_000L }))
    private val state = AppState().apply { selectedBudgetId = BUDGET }
    private var backs = 0
    private val navigation =
        AppNavigation(open = {}, reset = {}, replaceTop = {}, newTransaction = {}, selectTab = {}, back = { backs++ }, backToList = {})
    private val rent =
        LiveScheduleSummary("rent", "Rent", OVERDUE_DATE, "\"$OVERDUE_DATE\"", "checking", "Checking", null, -1_000, null, "is", true)

    @Test
    fun clearingRetirementClearsEverythingAndOffersUndoAfterThePageChanges() {
        val profiles = listOf(RetirementProfile(K401.id, birthYear = 1985))
        with(session.planning) { databases.scope().observe(BUDGET) }
        runBlocking {
            session.planning.saveRetirementSetup(BUDGET, listOf("US"), profiles, MaritalStatus.SINGLE)
            withTimeout(5_000) {
                while (session.planning.retirementProfiles != profiles || session.planning.maritalStatus == null) delay(10)
            }
        }
        show { RetirementScreen(state, navigation, session, emptyList()) }

        composeTestRule.onNodeWithText("Clear retirement setup").performScrollTo().performClick()
        composeTestRule.onNode(hasText("Clear") and hasAnyAncestor(isDialog())).performClick()

        composeTestRule.awaitWithMainLooper {
            session.transactions.undoNotice?.message == uiText(Res.string.retirement_clear_done)
        }
        composeTestRule.awaitWithMainLooper { session.planning.maritalStatus == null }
    }

    @Test
    fun postingTheLastScheduledPaymentStillOffersUndo() {
        showLastScheduledPayment()

        composeTestRule.onNodeWithText("Post now").performClick()

        composeTestRule.awaitWithMainLooper { session.transactions.undoNotice != null }
    }

    @Test
    fun deletingTheLastScheduledPaymentStillOffersUndo() {
        showLastScheduledPayment()

        composeTestRule.onNodeWithText("Delete").performScrollTo().performClick()
        confirmDelete()

        composeTestRule.awaitWithMainLooper { session.transactions.undoNotice != null }
    }

    @Test
    fun deletingTheLastUpcomingScheduleStillOffersUndo() {
        seed()
        show {
            UpcomingSchedulesScreen(state, session, listed(), emptyList(), emptyList())
        }

        composeTestRule.onNodeWithText("Rent").performClick()
        composeTestRule.onNodeWithText("Delete").performScrollTo().performClick()
        confirmDelete()

        composeTestRule.awaitWithMainLooper { session.transactions.undoNotice != null }
    }

    @Test
    fun usingMyScheduleChangeGoesBackOnceItNoLongerWaitsForAChoice() {
        seed()
        runBlocking {
            session.postScheduleWithUndo(BUDGET, rent, 0, null)
            repository.markScheduleActionRejected(repository.readScheduleActionQueue().single().operationId, CHANGED_ON_ANOTHER_DEVICE)
            session.schedules.refreshScheduleActionQueue(BUDGET)
        }
        show {
            session.schedules.pendingScheduleActions.singleOrNull()?.takeIf { it.waitsForNewerChoice() }?.let {
                NewerScheduleChangeScreen(it, state, session, navigation, listOf(rent), {})
            }
        }

        composeTestRule.onNodeWithText("Use my change").performScrollTo().performClick()

        composeTestRule.awaitWithMainLooper { backs > 0 }
        assertEquals(1, backs)
    }

    private fun seed() = runBlocking { seedCachedBudget(repository, AppPreferencesStore(database), withPendingWrite = false) }

    private fun listed() = if (session.schedules.pendingScheduleActions.isEmpty()) listOf(rent) else emptyList()

    private fun showLastScheduledPayment() {
        seed()
        show {
            val due = listed().map { ScheduledOccurrence(it, OVERDUE_DATE, OccurrenceStatus.MISSED) }
            ScheduledOccurrencesCard(state, session, navigation, due)
        }
        composeTestRule.onNodeWithText("Rent").performClick()
        composeTestRule.waitForIdle()
    }

    private fun confirmDelete() {
        composeTestRule.waitForIdle()
        composeTestRule.onAllNodes(hasText("Delete") and hasClickAction()).onLast().performClick()
    }

    private fun show(content: @Composable () -> Unit) {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) { content() }
        }
        composeTestRule.waitForIdle()
    }
}
