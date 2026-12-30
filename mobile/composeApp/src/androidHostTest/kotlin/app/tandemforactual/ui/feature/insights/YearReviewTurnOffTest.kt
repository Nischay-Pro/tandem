package app.tandemforactual.ui.feature.insights

import androidx.compose.runtime.Composable
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.room3.useReaderConnection
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.planning.isYearReviewOff
import app.tandemforactual.data.planning.setYearReviewOff
import app.tandemforactual.data.store.AppPreferencesStore
import app.tandemforactual.ui.TestDatabases
import app.tandemforactual.ui.app.appMenuItems
import app.tandemforactual.ui.app.shell.yearReviewReminder
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.planning.LastPlanningSync
import app.tandemforactual.ui.core.session.planning.PlanningSyncAccess
import app.tandemforactual.ui.core.session.planning.PlanningSyncBackend
import app.tandemforactual.ui.core.session.planning.saveYearReviewChoice
import app.tandemforactual.ui.core.session.stopWork
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.PlanningSyncStatus
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.feature.reports.ReportsDataCache
import app.tandemforactual.ui.feature.reports.ReportsScreen
import app.tandemforactual.ui.feature.settings.NotificationsScreen
import app.tandemforactual.ui.feature.settings.SettingsSearchScope
import app.tandemforactual.ui.feature.settings.YearReviewToggle
import app.tandemforactual.ui.feature.settings.settingsIndex
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.menu_year_review
import app.tandemforactual.ui.generated.resources.notifications_year_review
import app.tandemforactual.ui.generated.resources.route_year_review
import app.tandemforactual.ui.generated.resources.session_change_save_failed
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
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

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h923dp-mdpi")
class YearReviewTurnOffTest {
    @get:Rule(order = 0)
    val databases = TestDatabases()

    @get:Rule(order = 1)
    val composeTestRule = createComposeRule()

    private val database = databases.open()
    private val session = databases.track(TandemMobileSession(TandemApiClient(), database, { 1_000L }))
    private val observing = databases.scope()
    private val state = AppState().apply { selectedBudgetId = BUDGET }
    private val replaced = mutableListOf<AppRoute>()
    private var wentBack = 0
    private val navigation =
        AppNavigation(
            open = {},
            reset = {},
            replaceTop = { replaced += it },
            newTransaction = {},
            selectTab = {},
            back = { wentBack++ },
            backToList = {},
        )

    @Before
    fun observe(): Unit =
        runBlocking {
            database.useReaderConnection { }
            with(session.planning) { observing.observe(BUDGET) }
            withTimeout(5_000) { while (!session.planning.yearReviewLoaded(BUDGET)) delay(10) }
        }

    @After
    fun stopSessionWork() = runBlocking { session.stopWork() }

    @Test
    fun theReviewsMenuTurnsItOffAfterAskingAndGoesBack() {
        showReview()
        composeTestRule.onNodeWithContentDescription("Year in review options").performClick()
        composeTestRule.onNodeWithText("Turn off Year in review").performClick()
        composeTestRule.onNodeWithText("Turn off Year in review?").assertExists()
        composeTestRule.onNodeWithText("You can turn it on again in Settings.").assertExists()
        assertFalse(stored())
        composeTestRule.waitUntil(5_000) { composeTestRule.onAllNodesWithText("Turn off").fetchSemanticsNodes().size == 1 }

        composeTestRule.onNodeWithText("Turn off").performClick()

        composeTestRule.waitUntil(5_000) { wentBack > 0 }
        composeTestRule.waitForIdle()
        assertEquals(1, wentBack)
        assertEquals(emptyList(), replaced)
        assertTrue(stored())
    }

    @Test
    fun cancellingLeavesItOn() {
        showReview()
        composeTestRule.onNodeWithContentDescription("Year in review options").performClick()
        composeTestRule.onNodeWithText("Turn off Year in review").performClick()
        composeTestRule.onNodeWithText("Turn off Year in review?").assertExists()

        composeTestRule.onNodeWithText("Cancel").performClick()

        composeTestRule.onNodeWithText("Turn off Year in review?").assertDoesNotExist()
        assertFalse(stored())
        assertEquals(emptyList(), replaced)
    }

    @Test
    fun anOldReminderOrLinkOpenedWhileItIsOffLeadsToTheSwitch() {
        turnOff()

        showReview()

        composeTestRule.waitUntil(5_000) { replaced.isNotEmpty() }
        assertEquals(AppRoute.SETTINGS, replaced.first())
    }

    @Test
    fun theSwitchInSettingsBringsItBack() {
        turnOff()
        show { YearReviewToggle(state, session) }

        composeTestRule.onNode(isToggleable() and hasText("Year in review")).performClick()

        composeTestRule.waitUntil(5_000) { !session.planning.yearReviewOff(BUDGET) }
        composeTestRule.onNode(isToggleable() and hasText("Year in review")).assertIsOn()
        assertFalse(stored())
    }

    @Test
    fun reportsLeavesItOutWhileItIsOff() {
        show {
            ReportsScreen(state, session, ReportsDataCache(), {}, { _, _, _ -> }, {}, {})
        }
        composeTestRule.onNodeWithText("Dashboards").assertExists()
        composeTestRule.onNodeWithText("Year in review").assertExists()

        turnOff()

        composeTestRule.onNodeWithText("Year in review").assertDoesNotExist()
    }

    @Test
    fun theMenuLeavesItOutWhileItIsOff() {
        fun offered(yearReview: Boolean) =
            appMenuItems(
                advanced = true,
                ruleCount = 0,
                scheduleCount = 0,
                payeeCount = 0,
                conflictCount = 0,
                reimbursementsOwedMinor = 0,
                formatMoney = { it.toString() },
                readOnly = false,
                open = {},
                onAddTransaction = {},
                onScanReceipt = {},
                onManageBanks = {},
                onImportStatement = {},
                onFeedback = {},
                yearReview = yearReview,
            ).any { it.id == Res.string.menu_year_review.key }

        assertTrue(offered(true))
        assertFalse(offered(false))
    }

    @Test
    fun searchOffersTheSwitchButNotTheReminderWhileItIsOff() {
        fun titles(yearReview: Boolean) =
            settingsIndex(SettingsSearchScope(false, true, false, false, false, yearReview = yearReview)).map { it.title }

        assertTrue(Res.string.notifications_year_review in titles(true))
        assertFalse(Res.string.notifications_year_review in titles(false))
        assertTrue(Res.string.route_year_review in titles(false))
    }

    @Test
    fun theReminderSettingGoesWhileItIsOff() {
        show { NotificationsScreen(state, null, null, null, null, false, yearReviewOff = true) }

        composeTestRule.onNodeWithText("Year in review").assertDoesNotExist()
    }

    @Test
    fun noDecemberReminderWhileItIsOff(): Unit =
        runBlocking {
            val store = AppPreferencesStore(database)
            LastPlanningSync.save(database, "other", PlanningSyncStatus.OFF)
            LastPlanningSync.save(database, BUDGET, PlanningSyncStatus.SYNCED)
            assertNotNull(session.yearReviewReminder(store, "other", "2026-12-05"))

            turnOff()

            assertNull(session.yearReviewReminder(store, BUDGET, "2026-12-05"))
        }

    @Test
    fun theDecemberReminderWaitsForTheFirstSync(): Unit =
        runBlocking {
            val store = AppPreferencesStore(database)
            assertNull(session.yearReviewReminder(store, BUDGET, "2026-12-05"))
            LastPlanningSync.save(database, BUDGET, PlanningSyncStatus.WAITING)
            assertNull(session.yearReviewReminder(store, BUDGET, "2026-12-05"))

            LastPlanningSync.save(database, BUDGET, PlanningSyncStatus.SYNCED)
            // A later attempt that has to wait doesn't undo what an earlier sync brought.
            LastPlanningSync.save(database, BUDGET, PlanningSyncStatus.WAITING)

            assertNotNull(session.yearReviewReminder(store, BUDGET, "2026-12-05"))
        }

    @Test
    fun confirmingTwiceGoesBackOnce() {
        showReview()
        composeTestRule.onNodeWithContentDescription("Year in review options").performClick()
        composeTestRule.onNodeWithText("Turn off Year in review").performClick()
        composeTestRule.waitUntil(5_000) { composeTestRule.onAllNodesWithText("Turn off").fetchSemanticsNodes().size == 1 }
        val button = composeTestRule.onNodeWithText("Turn off").fetchSemanticsNode()
        val confirm = checkNotNull(button.config[SemanticsActions.OnClick].action)

        composeTestRule.runOnUiThread {
            confirm()
            confirm()
        }

        composeTestRule.waitUntil(5_000) { wentBack > 0 }
        repeat(20) {
            composeTestRule.waitForIdle()
            Thread.sleep(25)
        }
        assertEquals(1, wentBack)
    }

    @Test
    fun aSyncBeforeTheSyncChoiceIsReadIsNotTheFirstSync(): Unit =
        runBlocking {
            session.planning.sync(BUDGET)
            assertFalse(session.planning.firstSyncDone(BUDGET))

            session.planning.syncAccess = PlanningSyncAccess(PlanningSyncBackend.OFF)
            session.planning.sync(BUDGET)

            assertTrue(session.planning.firstSyncDone(BUDGET))
        }

    @Test
    fun aChoiceThatCannotBeSavedSaysSo() {
        session.saveYearReviewChoice(BUDGET, { false })

        composeTestRule.waitUntil(5_000) { session.transactions.undoNotice != null }
        assertEquals(uiText(Res.string.session_change_save_failed), session.transactions.undoNotice?.message)
    }

    private fun turnOff() {
        runBlocking {
            checkNotNull(session.planning.planningStore(BUDGET)).setYearReviewOff(true)
            withTimeout(5_000) { while (!session.planning.yearReviewOff(BUDGET)) delay(10) }
        }
    }

    private fun stored(): Boolean = runBlocking { checkNotNull(session.planning.planningStore(BUDGET)).isYearReviewOff() }

    private fun showReview() = show { YearReviewScreen(state, navigation, session, emptyList(), null) }

    private fun show(content: @Composable () -> Unit) {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) { content() }
        }
    }

    private companion object {
        const val BUDGET = "budget"
    }
}
