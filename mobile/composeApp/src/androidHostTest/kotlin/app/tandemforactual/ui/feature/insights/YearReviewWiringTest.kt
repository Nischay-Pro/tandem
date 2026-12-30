@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.insights

import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performTextInput
import androidx.room3.useReaderConnection
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.planning.setYearReviewOff
import app.tandemforactual.data.store.AppPreferencesStore
import app.tandemforactual.data.store.LocalAlert
import app.tandemforactual.ui.TestDatabases
import app.tandemforactual.ui.app.sampleScreenContext
import app.tandemforactual.ui.app.screenRegistry
import app.tandemforactual.ui.app.shell.AppShellState
import app.tandemforactual.ui.app.shell.BudgetScopedShellState
import app.tandemforactual.ui.app.shell.LocalAlertEffects
import app.tandemforactual.ui.app.shell.ShellChromeState
import app.tandemforactual.ui.app.shell.ShellContext
import app.tandemforactual.ui.app.shell.ShellMenu
import app.tandemforactual.ui.app.shell.ShellNavigator
import app.tandemforactual.ui.app.shell.testShellEnvironment
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.planning.LastPlanningSync
import app.tandemforactual.ui.core.session.stopWork
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppRouteEntry
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.MainCloudStatus
import app.tandemforactual.ui.core.state.PlanningSyncStatus
import app.tandemforactual.ui.design.feedback.TandemHaptics
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.design.theme.currentWindowSizeInfo
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Each place that offers the review follows the budget's switch. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h2400dp-mdpi")
class YearReviewWiringTest {
    @get:Rule(order = 0)
    val databases = TestDatabases()

    @get:Rule(order = 1)
    val composeTestRule = createComposeRule()

    private val database = databases.open()
    private val session = databases.track(TandemMobileSession(TandemApiClient(), database, { 1_000L }))
    private val observing = databases.scope()
    private val state = AppState().apply { selectedBudgetId = BUDGET }

    @Before
    fun observe(): Unit =
        runBlocking {
            database.useReaderConnection { }
            with(session.planning) { observing.observe(BUDGET) }
        }

    @After
    fun stopSessionWork() = runBlocking { session.stopWork() }

    @Test
    fun theAppMenuFollowsTheSwitch() {
        state.menuOpen = true
        show { Menu() }

        assertOfferGoesWhenTurnedOff()
    }

    @Test
    fun theNotificationsPageFollowsTheSwitch() {
        show { screenRegistry.getValue(AppRoute.NOTIFICATIONS)(sampleScreenContext(AppRoute.NOTIFICATIONS, state, session)) }
        assertTrue(named() > 0)

        turnOff()

        assertEquals(0, named())
    }

    @Test
    fun settingsSearchFollowsTheSwitch() {
        show { screenRegistry.getValue(AppRoute.SETTINGS)(sampleScreenContext(AppRoute.SETTINGS, state, session)) }

        assertOfferGoesWhenTurnedOff()
    }

    /** Searching for it finds one entry fewer once it is off; the search field holds the words too. */
    private fun assertOfferGoesWhenTurnedOff() {
        composeTestRule.onNode(hasSetTextAction()).performTextInput("Year in review")
        composeTestRule.waitForIdle()
        val offered = named()
        assertTrue(offered > 1, "Offered $offered")

        turnOff()

        assertEquals(offered - 1, named())
    }

    private fun named(): Int = composeTestRule.onAllNodesWithText("Year in review").fetchSemanticsNodes().size

    @Test
    fun theDecemberReminderIsPostedOnlyWhileItIsOn() {
        val posted = CopyOnWriteArrayList<LocalAlert>()
        state.yearReviewAlerts = true
        state.settingsStorageReady = true
        runBlocking { LastPlanningSync.save(database, BUDGET, PlanningSyncStatus.SYNCED) }
        turnOff()

        show {
            LocalAlertEffects({ posted += it }, state, session, AppPreferencesStore(database), today = { "2026-12-05" })
        }
        repeat(20) {
            composeTestRule.waitForIdle()
            Thread.sleep(25)
        }

        assertEquals(emptyList(), posted.toList())
    }

    @Test
    fun theDecemberReminderArrivesWhileItIsOn() {
        val posted = CopyOnWriteArrayList<LocalAlert>()
        state.yearReviewAlerts = true
        state.settingsStorageReady = true
        runBlocking { LastPlanningSync.save(database, BUDGET, PlanningSyncStatus.SYNCED) }

        show {
            LocalAlertEffects({ posted += it }, state, session, AppPreferencesStore(database), today = { "2026-12-05" })
        }

        composeTestRule.waitUntil(5_000) {
            composeTestRule.waitForIdle()
            posted.isNotEmpty()
        }
    }

    @Composable
    private fun Menu() {
        val shell =
            AppShellState(
                remember { listOf(AppRouteEntry(AppRoute.HOME, 1)).toMutableStateList() },
                remember { mutableStateOf(10L) },
                remember { mutableStateOf("") },
                remember { mutableStateOf(false) },
            )
        val ctx =
            ShellContext(
                testShellEnvironment(),
                state,
                shell,
                BudgetScopedShellState(),
                session,
                ShellNavigator(shell, state, rememberCoroutineScope(), true),
                rememberSaveableStateHolder(),
                LocalUriHandler.current,
                TandemHaptics(LocalHapticFeedback.current, enabled = false),
            )
        ShellMenu(ShellChromeState(ctx, currentWindowSizeInfo(), MainCloudStatus.OFFLINE, remember { mutableStateOf(0L) }))
    }

    private fun turnOff() {
        runBlocking {
            checkNotNull(session.planning.planningStore(BUDGET)).setYearReviewOff(true)
            withTimeout(5_000) { while (!session.planning.yearReviewOff(BUDGET)) delay(10) }
        }
        composeTestRule.waitForIdle()
    }

    private fun show(content: @Composable () -> Unit) {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) { content() }
        }
    }

    private companion object {
        const val BUDGET = "budget"
    }
}
