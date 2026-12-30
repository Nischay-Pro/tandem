package app.tandemforactual.ui.feature.sync

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.api.client.WebDavClient
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.planning.DeviceFolderFiles
import app.tandemforactual.data.planning.DevicePlanningFolder
import app.tandemforactual.data.planning.PlanningFolderProblem
import app.tandemforactual.data.planning.SavingsGoal
import app.tandemforactual.data.planning.savingsGoals
import app.tandemforactual.ui.BUDGET
import app.tandemforactual.ui.LOCATION
import app.tandemforactual.ui.MemoryCredentialStore
import app.tandemforactual.ui.TestDatabases
import app.tandemforactual.ui.URL
import app.tandemforactual.ui.app.shell.PlanningSyncAccessEffect
import app.tandemforactual.ui.awaitBesideCompose
import app.tandemforactual.ui.core.session.AutomaticBackupSettings
import app.tandemforactual.ui.core.session.BackupSecrets
import app.tandemforactual.ui.core.session.LocalBackupSecrets
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.planning.LocalPlanningFolders
import app.tandemforactual.ui.core.session.planning.PlanningFolderKind
import app.tandemforactual.ui.core.session.planning.PlanningFolders
import app.tandemforactual.ui.core.session.planning.PlanningSyncAccess
import app.tandemforactual.ui.core.session.planning.PlanningSyncBackend
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.PlanningSyncStatus
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.feature.budget.SyncPreferencesScreen
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import java.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PlanningSyncFolderChoiceTest {
    /** A cloud-synced folder in memory that every device shares; access to it, or the folder itself, can be lost. */
    private class SharedFolder : DeviceFolderFiles {
        val files = linkedMapOf<String, ByteArray>()
        var problem: PlanningFolderProblem? = null

        override fun problem() = problem

        override fun names() = files.keys.toList()

        override fun downloaded(name: String) = true

        override fun startDownload(name: String) = Unit

        override fun read(name: String) = files[name]?.copyOf()

        override fun write(
            name: String,
            bytes: ByteArray,
        ) {
            files[name] = bytes.copyOf()
        }

        override fun delete(name: String) {
            files.remove(name)
        }
    }

    private companion object {
        const val SLOW_RECORD_MILLIS = 500L
    }

    @get:Rule(order = 0)
    val databases = TestDatabases()

    @get:Rule(order = 1)
    val composeTestRule = createComposeRule()

    private val folder = SharedFolder()
    private var picked = 0
    private val folders =
        PlanningFolders(PlanningFolderKind.DEVICE, open = { DevicePlanningFolder(folder) }) { onPicked ->
            {
                picked += 1
                onPicked(LOCATION, "Tandem")
            }
        }
    private val secrets = BackupSecrets(MemoryCredentialStore(), MemoryCredentialStore("secret"))
    private val state =
        AppState().apply {
            selectedBudgetId = BUDGET
            settingsStorageReady = true
        }
    private val navigation =
        AppNavigation(open = {}, reset = {}, replaceTop = {}, newTransaction = {}, selectTab = {}, back = {}, backToList = {})
    private val house = SavingsGoal("g", "House", 1_000_000, "EUR")

    private fun device(
        access: PlanningSyncAccess = PlanningSyncAccess(PlanningSyncBackend.GATEWAY),
        database: TandemDatabase = databases.open(),
    ): TandemMobileSession = TandemMobileSession(TandemApiClient(), database, { 1_000L }).apply { planning.syncAccess = access }

    private fun folderAccess() = PlanningSyncAccess(PlanningSyncBackend.FOLDER, folder = LOCATION, openFolder = folders.open)

    private fun showPreferences(session: TandemMobileSession) =
        show {
            PlanningSyncAccessEffect(state, session)
            SyncPreferencesScreen(state, session, navigation, backgroundSyncSupported = false)
        }

    private fun show(content: @Composable () -> Unit) {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                CompositionLocalProvider(LocalPlanningFolders provides folders, LocalBackupSecrets provides secrets) { content() }
            }
        }
    }

    private fun waitForText(text: String) =
        composeTestRule.waitUntil(5_000) {
            composeTestRule.onAllNodes(hasText(text, substring = true)).fetchSemanticsNodes().isNotEmpty()
        }

    @Test
    fun choosingAFolderOnThisDevicePicksOneAndSyncsStraightAway() {
        lateinit var phone: TandemMobileSession
        // Slow to record its sync, so the page's sync still holds the exchange lock when the tablet's starts.
        val slowToRecord =
            databases.open {
                if (phone.planning.syncStatus == PlanningSyncStatus.SYNCED) Thread.sleep(SLOW_RECORD_MILLIS)
            }
        phone = device(database = slowToRecord)
        runBlocking { phone.planning.saveSavingsGoal(BUDGET, house) }
        showPreferences(phone)

        composeTestRule.onNodeWithText("Folder on this device").performScrollTo().performClick()
        composeTestRule.waitUntil(5_000) { state.planningSyncBackend == PlanningSyncBackend.FOLDER }
        assertEquals(1, picked)
        composeTestRule.waitUntil(10_000) { phone.planning.syncStatus == PlanningSyncStatus.SYNCED }
        assertEquals(true, folder.files.keys.any { it.endsWith(".batch") })
        waitForText("Change folder")
        val restored = AppState().apply { restorePersistentSettings(state.persistentSettings()) }
        assertEquals(LOCATION to "Tandem", restored.planningSyncFolder to restored.planningSyncFolderLabel)

        val tablet = device(folderAccess())
        tablet.planning.keyring.setRecoveryKey(BUDGET, phone.planning.keyring.recoveryKey(BUDGET))
        composeTestRule.awaitBesideCompose(databases.scope()) { tablet.planning.sync(BUDGET) }
        assertEquals(PlanningSyncStatus.SYNCED, tablet.planning.syncStatus)
        val goals =
            runBlocking {
                tablet.planning
                    .planningStore(BUDGET)!!
                    .savingsGoals()
                    .first()
            }
        assertEquals(listOf("House"), goals.map { it.name })
    }

    @Test
    fun syncCenterSaysTheFolderCantBeOpenedAndLeadsToSyncPreferences() {
        val phone = device(folderAccess())
        folder.problem = PlanningFolderProblem.ACCESS_LOST
        runBlocking { phone.planning.sync(BUDGET) }
        assertEquals(PlanningSyncStatus.FOLDER_ACCESS_LOST, phone.planning.syncStatus)
        var opened = 0
        show {
            SyncCenterServices(
                state,
                phone,
                onRecoveryKey = {},
                onSyncPreferences = { opened += 1 },
                onReceiptPhotos = {},
                onBudgetPassword = {},
            )
        }

        waitForText("Can’t open the planning folder")
        composeTestRule.onNodeWithText("Tandem can’t open the folder anymore", substring = true).assertExists()
        composeTestRule.onNodeWithText("Can’t open the planning folder").performClick()
        assertEquals(1, opened)
    }

    @Test
    fun aMissingFolderCanBePickedAgainInSyncPreferences() {
        state.planningSyncBackend = PlanningSyncBackend.FOLDER
        state.planningSyncFolder = LOCATION
        state.planningSyncFolderLabel = "Tandem"
        val phone = device(folderAccess())
        folder.problem = PlanningFolderProblem.MISSING
        runBlocking { phone.planning.sync(BUDGET) }
        assertEquals(PlanningSyncStatus.FOLDER_MISSING, phone.planning.syncStatus)
        showPreferences(phone)

        waitForText("Tandem can’t find the folder")
        folder.problem = null
        composeTestRule.onNodeWithText("Pick folder again").performScrollTo().performClick()
        assertEquals(1, picked)
        composeTestRule.waitUntil(10_000) { phone.planning.syncStatus == PlanningSyncStatus.SYNCED }
    }

    @Test
    fun aRejectedWebDavPasswordAsksToSetUpWebDavAgainAndAnUnreachableServerWaits() {
        state.planningSyncBackend = PlanningSyncBackend.WEBDAV
        state.automaticBackup = AutomaticBackupSettings(webDavUrl = URL, webDavUser = "sam")
        val phone = device(PlanningSyncAccess(PlanningSyncBackend.WEBDAV, URL, "sam", { "wrong" }))
        phone.planning.route.connect = { url, user, password ->
            WebDavClient(HttpClient(MockEngine { respond("", HttpStatusCode.Unauthorized) }), url, user, password)
        }
        runBlocking { phone.planning.sync(BUDGET) }
        assertEquals(PlanningSyncStatus.FOLDER_REJECTED, phone.planning.syncStatus)
        showPreferences(phone)

        waitForText("Set up WebDAV again to keep syncing planning details.")
        composeTestRule.onNodeWithText("Set up WebDAV").performScrollTo().performClick()
        waitForText("Automatic backups and planning details sync use the same folder and password.")
        composeTestRule.onNodeWithText("Check and save").assertExists()

        phone.planning.route.connect = { url, user, password ->
            WebDavClient(HttpClient(MockEngine { throw IOException("offline") }), url, user, password)
        }
        composeTestRule.awaitBesideCompose(databases.scope()) { phone.planning.sync(BUDGET) }
        assertEquals(PlanningSyncStatus.WAITING, phone.planning.syncStatus)
    }

    @Test
    fun choosingWebDavBeforeItIsSetUpOpensItsSetup() {
        showPreferences(device())

        composeTestRule
            .onNodeWithText("Set up a WebDAV folder. Automatic backups use the same folder and password.")
            .performScrollTo()
            .performClick()
        waitForText("Check and save")
        assertEquals(PlanningSyncBackend.GATEWAY, state.planningSyncBackend)
    }
}
