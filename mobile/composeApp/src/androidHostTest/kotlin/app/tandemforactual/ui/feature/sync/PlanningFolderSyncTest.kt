package app.tandemforactual.ui.feature.sync

import androidx.compose.runtime.Composable
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.api.client.WebDavClient
import app.tandemforactual.data.planning.SavingsGoal
import app.tandemforactual.data.planning.savingsGoals
import app.tandemforactual.ui.BUDGET
import app.tandemforactual.ui.TestDatabases
import app.tandemforactual.ui.core.session.AutomaticBackupSettings
import app.tandemforactual.ui.core.session.TandemMobileSession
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
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.OutgoingContent
import io.ktor.http.decodeURLPart
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PlanningFolderSyncTest {
    /** A WebDAV folder in memory that every device in the test shares. */
    private class FakeDav {
        val files = linkedMapOf<String, ByteArray>()

        fun connect(
            url: String,
            user: String,
            password: String,
        ) = WebDavClient(HttpClient(MockEngine { request -> reply(request) }), url, user, password)

        private fun MockRequestHandleScope.reply(request: HttpRequestData) =
            when (request.method.value) {
                "PROPFIND" -> {
                    val items = files.keys.joinToString("") { "<d:response><d:href>/dav/$it</d:href></d:response>" }
                    respond(
                        "<d:multistatus><d:response><d:href>/dav/</d:href></d:response>$items</d:multistatus>",
                        HttpStatusCode.MultiStatus,
                    )
                }

                "PUT" -> {
                    val key =
                        request.url.encodedPath
                            .substringAfterLast('/')
                            .decodeURLPart()
                    files[key] = (request.body as OutgoingContent.ByteArrayContent).bytes()
                    respond("", HttpStatusCode.Created)
                }

                "MOVE" -> {
                    val destination = request.headers["Destination"]?.takeIf { it.isNotBlank() }
                    val to = destination?.substringAfterLast('/')?.decodeURLPart().orEmpty()
                    val exists = to in files
                    when {
                        to.isEmpty() -> {
                            respond("", HttpStatusCode.BadRequest)
                        }

                        exists && request.headers["Overwrite"] == "F" -> {
                            respond("", HttpStatusCode.PreconditionFailed)
                        }

                        else -> {
                            val from =
                                request.url.encodedPath
                                    .substringAfterLast('/')
                                    .decodeURLPart()
                            val moved = files.remove(from)
                            if (moved != null) files[to] = moved
                            respond(
                                "",
                                when {
                                    moved == null -> HttpStatusCode.NotFound
                                    exists -> HttpStatusCode.NoContent
                                    else -> HttpStatusCode.Created
                                },
                            )
                        }
                    }
                }

                "GET" -> {
                    val key =
                        request.url.encodedPath
                            .substringAfterLast('/')
                            .decodeURLPart()
                    files[key]?.let { respond(it, HttpStatusCode.OK) }
                        ?: respond("", HttpStatusCode.NotFound)
                }

                "DELETE" -> {
                    val key =
                        request.url.encodedPath
                            .substringAfterLast('/')
                            .decodeURLPart()
                    files.remove(key)
                    respond("", HttpStatusCode.NoContent)
                }

                else -> {
                    respond("", HttpStatusCode.MethodNotAllowed)
                }
            }
    }

    @get:Rule(order = 0)
    val databases = TestDatabases()

    @get:Rule(order = 1)
    val composeTestRule = createComposeRule()

    private val dav = FakeDav()
    private val observing = databases.scope()
    private val state = AppState().apply { selectedBudgetId = BUDGET }
    private val navigation =
        AppNavigation(open = {}, reset = {}, replaceTop = {}, newTransaction = {}, selectTab = {}, back = {}, backToList = {})
    private val house = SavingsGoal("g", "House", 1_000_000, "EUR")

    private fun device(backend: PlanningSyncBackend = PlanningSyncBackend.WEBDAV): TandemMobileSession {
        val database = databases.open()
        return TandemMobileSession(TandemApiClient(), database, { 1_000L }).apply {
            planning.route.connect = dav::connect
            planning.syncAccess = PlanningSyncAccess(backend, "https://cloud.example/dav", "sam", webDavPassword = { "secret" })
        }
    }

    private fun show(content: @Composable () -> Unit) {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) { content() }
        }
    }

    private fun waitForText(text: String) =
        composeTestRule.waitUntil(5_000) {
            composeTestRule.onAllNodes(hasText(text, substring = true)).fetchSemanticsNodes().isNotEmpty()
        }

    @Test
    fun eachBackendCanBeChosenInSyncPreferences() {
        state.automaticBackup = AutomaticBackupSettings(webDavUrl = "https://cloud.example/dav", webDavUser = "sam")
        show { SyncPreferencesScreen(state, device(PlanningSyncBackend.GATEWAY), navigation, backgroundSyncSupported = false) }
        assertEquals(PlanningSyncBackend.GATEWAY, state.planningSyncBackend)

        composeTestRule
            .onNodeWithText("Uses the same WebDAV folder and password as Automatic backups. Everything kept there is encrypted.")
            .performScrollTo()
            .performClick()
        composeTestRule.waitUntil(5_000) { state.planningSyncBackend == PlanningSyncBackend.WEBDAV }
        composeTestRule.onNodeWithText("Planning details stay on this device.").performScrollTo().performClick()
        composeTestRule.waitUntil(5_000) { state.planningSyncBackend == PlanningSyncBackend.OFF }
        assertEquals("OFF", state.persistentSettings()[PlanningSyncBackend.KEY])
        assertEquals(
            PlanningSyncBackend.OFF,
            AppState().apply { restorePersistentSettings(state.persistentSettings()) }.planningSyncBackend,
        )
        composeTestRule.onNodeWithText("Uses your server when it runs Tandem Extension Sync.").performScrollTo().performClick()
        composeTestRule.waitUntil(5_000) { state.planningSyncBackend == PlanningSyncBackend.GATEWAY }
    }

    @Test
    fun planningDetailsSyncThroughAWebDavFolderWithTheSameStatusAndPendingChanges() {
        val phone = device()
        with(phone.planning) { observing.observe(BUDGET) }
        runBlocking { phone.planning.saveSavingsGoal(BUDGET, house) }
        show { SyncCenterServices(state, phone, onRecoveryKey = {}, onSyncPreferences = {}, onReceiptPhotos = {}, onBudgetPassword = {}) }

        waitForText("Waiting for your WebDAV folder")
        composeTestRule.waitUntil(5_000) { syncCenterWork(state, phone).extensionWaiting.isNotEmpty() }
        runBlocking { phone.planning.sync(BUDGET) }
        assertEquals(PlanningSyncStatus.SYNCED, phone.planning.syncStatus)
        waitForText("Planning details synced")
        composeTestRule.waitUntil(5_000) { syncCenterWork(state, phone).extensionWaiting.isEmpty() }
        assertTrue(dav.files.keys.any { it.startsWith("tandem-planning-") && it.endsWith(".batch") })
        assertTrue(dav.files.values.none { "House" in it.decodeToString() })

        val tablet = device()
        tablet.planning.keyring.setRecoveryKey(BUDGET, phone.planning.keyring.recoveryKey(BUDGET))
        runBlocking { tablet.planning.sync(BUDGET) }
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
    fun turningPlanningSyncOffKeepsDetailsOnThisDevice() {
        val phone = device(PlanningSyncBackend.OFF)
        runBlocking {
            phone.planning.saveSavingsGoal(BUDGET, house)
            phone.planning.sync(BUDGET)
        }
        show { SyncCenterServices(state, phone, onRecoveryKey = {}, onSyncPreferences = {}, onReceiptPhotos = {}, onBudgetPassword = {}) }

        assertEquals(PlanningSyncStatus.OFF, phone.planning.syncStatus)
        assertTrue(dav.files.isEmpty())
        waitForText("Off on this device")
        composeTestRule.onNodeWithText("Planning details stay on this device. Choose where they sync in Sync preferences.").assertExists()
    }
}
