package app.tandemforactual.ui.app.shell

import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.junit4.v2.createComposeRule
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.ui.core.platform.AppPresence
import app.tandemforactual.ui.core.session.BEFORE
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.newDatabase
import app.tandemforactual.ui.core.session.saveEarlierBudget
import app.tandemforactual.ui.core.session.stopWork
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppRouteEntry
import app.tandemforactual.ui.core.state.AppState
import kotlin.test.assertEquals
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** A start when the chosen budget has no copy here yet, as after closing the app while it downloaded. */
@RunWith(RobolectricTestRunner::class)
class StartupBudgetTest {
    @get:Rule
    val compose = createComposeRule()

    private val database = newDatabase()
    private val session = TandemMobileSession(TandemApiClient(), database, { 1_000L })

    @After
    fun close() {
        runBlocking { session.stopWork() }
        database.close()
    }

    @Test
    fun aChosenEncryptedBudgetIsAskedForItsPasswordInsteadOfOpeningAnotherCopy() {
        val state = start(encrypted = true)

        assertEquals("budget-1", state.selectedBudgetId)
    }

    @Test
    fun aChosenUnencryptedBudgetThatIsGoneStillGivesWayToASavedOne() {
        val state = start(encrypted = false)

        assertEquals(BEFORE, state.selectedBudgetId)
    }

    private fun start(encrypted: Boolean): AppState {
        runBlocking { LocalBudgetRepository(database) { 1_000L }.saveEarlierBudget() }
        val state =
            AppState().apply {
                selectedBudgetId = "budget-1"
                selectedBudget = "Household"
                selectedBudgetEncrypted = encrypted
                settingsStorageReady = true
                permissionsReviewed = true
                hasCompletedSyncOnboarding = true
            }
        val shell =
            AppShellState(
                mutableStateListOf(AppRouteEntry(AppRoute.STARTUP, 1L)),
                mutableStateOf(2L),
                mutableStateOf(""),
                mutableStateOf(false),
            )
        val navigator = ShellNavigator(shell, state, CoroutineScope(Dispatchers.Unconfined), reduceMotion = true)
        compose.setContent { StartupEffects(environment(), state, shell, navigator, session) }
        compose.waitUntil(10_000L) { shell.backStack.last().route != AppRoute.STARTUP }
        val expected = if (encrypted) listOf(AppRoute.BUDGET_CHOOSER, AppRoute.BUDGET_UNLOCK) else listOf(AppRoute.HOME)
        assertEquals(expected, shell.backStack.map { it.route })
        return state
    }

    private fun environment() =
        ShellEnvironment(
            deviceName = "test",
            database = database,
            deviceCredentialStore = null,
            nowEpochMillis = { 1_000L },
            allowInsecurePrivateNetwork = false,
            onBackgroundSyncSettingsChanged = null,
            onSystemAppearanceChanged = null,
            onRequestNotificationPermission = null,
            onOpenNotificationSettings = null,
            notificationPermissionEnabled = null,
            onToggleNotificationPermission = null,
            onStartupComplete = null,
            appResumeEvents = emptyFlow(),
            presence = AppPresence(),
            networkRestoredEvents = emptyFlow(),
            deviceAuthenticator = null,
            encryptedBudgetVault = null,
            currentNetwork = MutableStateFlow(null),
            crashReports = null,
            onShareText = null,
            windowHinge = MutableStateFlow(null),
            screenshotScript = null,
            actualBudgetFiles = null,
            planningKeyStore = null,
            postLocalAlert = null,
        )
}
