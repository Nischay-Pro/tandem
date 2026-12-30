package app.tandemforactual.ui.feature.sync

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.api.client.restoreStoredSession
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.planning.DeviceFolderFiles
import app.tandemforactual.data.planning.DevicePlanningFolder
import app.tandemforactual.data.planning.PlanningFolderProblem
import app.tandemforactual.data.planning.SavingsGoal
import app.tandemforactual.data.planning.savingsGoals
import app.tandemforactual.ui.BUDGET
import app.tandemforactual.ui.LOCATION
import app.tandemforactual.ui.MemoryCredentialStore
import app.tandemforactual.ui.SESSION
import app.tandemforactual.ui.TestDatabases
import app.tandemforactual.ui.awaitBesideCompose
import app.tandemforactual.ui.core.security.DeviceAuthResult
import app.tandemforactual.ui.core.security.DeviceAuthenticator
import app.tandemforactual.ui.core.security.LocalDeviceAuthenticator
import app.tandemforactual.ui.core.session.BackupSecrets
import app.tandemforactual.ui.core.session.LocalBackupSecrets
import app.tandemforactual.ui.core.session.PlanningKeyring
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
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlin.test.assertEquals
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Rule

internal abstract class PlanningStartOverFixture {
    protected class SharedFolder : DeviceFolderFiles {
        val files = linkedMapOf<String, ByteArray>()

        var unavailable: PlanningFolderProblem? = null
        var afterKeyRead: (() -> Unit)? = null

        override fun problem(): PlanningFolderProblem? = unavailable

        override fun names() = files.keys.toList()

        override fun downloaded(name: String) = true

        override fun startDownload(name: String) = Unit

        override fun read(name: String) = files[name]?.copyOf().also { if (name.endsWith(".key")) afterKeyRead?.invoke() }

        var beforeKeyWrite: (() -> Unit)? = null
        var afterKeyWrite: (() -> Unit)? = null

        override fun write(
            name: String,
            bytes: ByteArray,
        ) {
            if (name.endsWith(".key")) beforeKeyWrite?.invoke()
            files[name] = bytes.copyOf()
            if (name.endsWith(".key")) afterKeyWrite?.invoke()
        }

        override fun delete(name: String) {
            files.remove(name)
        }
    }

    @get:Rule(order = 0)
    val databases = TestDatabases()

    @get:Rule(order = 1)
    val composeTestRule = createComposeRule()

    protected val folder = SharedFolder()
    protected val folders =
        PlanningFolders(PlanningFolderKind.DEVICE, open = { DevicePlanningFolder(folder) }) { onPicked -> { onPicked(LOCATION, "Tandem") } }
    protected val secrets = BackupSecrets(MemoryCredentialStore(), MemoryCredentialStore("secret"))
    protected val state =
        AppState().apply {
            selectedBudgetId = BUDGET
            settingsStorageReady = true
        }
    protected val navigation =
        AppNavigation(open = {}, reset = {}, replaceTop = {}, newTransaction = {}, selectTab = {}, back = {}, backToList = {})

    protected var serverOnline = true
    protected var serverEncrypted = false
    protected var serverBudget = BUDGET

    protected fun actualServer(): TandemApiClient {
        val http =
            HttpClient(
                MockEngine { request ->
                    when {
                        !serverOnline -> {
                            respond("", HttpStatusCode.ServiceUnavailable)
                        }

                        request.url.encodedPath.endsWith("/sync/list-user-files") -> {
                            val encryptKeyId = if (serverEncrypted) "\"key-1\"" else "null"
                            val file = """{"fileId":"f1","groupId":"$serverBudget","name":"Home","encryptKeyId":$encryptKeyId}"""
                            respond("""{"status":"ok","data":[$file]}""", HttpStatusCode.OK, headersOf("Content-Type", "application/json"))
                        }

                        else -> {
                            respond("""{"status":"ok","data":{}}""", HttpStatusCode.OK, headersOf("Content-Type", "application/json"))
                        }
                    }
                },
            )
        return TandemApiClient(http = http).also { runBlocking { it.restoreStoredSession(SESSION) } }
    }

    protected fun device(
        database: TandemDatabase = databases.open(),
        keys: MemoryCredentialStore? = null,
    ): TandemMobileSession =
        TandemMobileSession(actualServer(), database, { 1_000L }).apply {
            planning.syncAccess = PlanningSyncAccess(PlanningSyncBackend.FOLDER, folder = LOCATION, openFolder = folders.open)
            keys?.let { planning.keyring = PlanningKeyring(it) }
        }

    protected fun goAwayAfterNextKeyRead() {
        folder.afterKeyRead = {
            folder.afterKeyRead = null
            folder.unavailable = PlanningFolderProblem.ACCESS_LOST
        }
    }

    protected fun timeOutAfterNextKeyWrite() {
        folder.afterKeyWrite = {
            folder.afterKeyWrite = null
            folder.unavailable = PlanningFolderProblem.ACCESS_LOST
            throw java.io.IOException("timed out")
        }
    }

    protected fun oldKeyFilesGone() =
        folder.files.keys
            .filter { !it.endsWith(".key") }
            .all { it.split('-')[3] == sharedKeyId().take(8) }

    protected fun sharedKeyId(): String =
        Json
            .parseToJsonElement(folder.files.getValue(folder.files.keys.single { it.endsWith(".key") }).decodeToString())
            .jsonObject
            .getValue("keyId")
            .jsonPrimitive
            .content

    /** For a sync run once a page is up, which may have started one of its own. */
    protected fun <T> besideCompose(work: suspend () -> T): T = composeTestRule.awaitBesideCompose(databases.scope(), work)

    protected fun stuckDevice(
        goal: String,
        database: TandemDatabase = databases.open(),
        keys: MemoryCredentialStore? = null,
    ): TandemMobileSession =
        device(database, keys).also {
            runBlocking {
                it.planning.saveSavingsGoal(BUDGET, SavingsGoal(goal, goal, 1_000, "EUR"))
                it.planning.sync(BUDGET)
            }
            assertEquals(PlanningSyncStatus.NEEDS_RECOVERY_KEY, it.planning.syncStatus)
        }

    protected fun syncedPhone(): TandemMobileSession =
        device().also {
            runBlocking {
                it.planning.saveSavingsGoal(BUDGET, SavingsGoal("House", "House", 1_000_000, "EUR"))
                it.planning.sync(BUDGET)
            }
        }

    protected var authPrompts = 0

    protected val authenticator =
        object : DeviceAuthenticator {
            override fun isAvailable() = true

            override fun authenticate(
                title: String,
                onResult: (DeviceAuthResult) -> Unit,
            ) {
                authPrompts++
                onResult(DeviceAuthResult.SUCCESS)
            }
        }

    protected fun show(
        deviceAuthenticator: DeviceAuthenticator? = authenticator,
        content: @Composable () -> Unit,
    ) {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                CompositionLocalProvider(
                    LocalPlanningFolders provides folders,
                    LocalBackupSecrets provides secrets,
                    LocalDeviceAuthenticator provides deviceAuthenticator,
                ) { content() }
            }
        }
    }

    protected fun revealBehindTheAppLock(key: String) {
        composeTestRule.onNodeWithText(key).assertDoesNotExist()
        composeTestRule.onNodeWithText("Copy key").assertDoesNotExist()
        composeTestRule.onNodeWithText("Share key").assertDoesNotExist()
        composeTestRule.onNodeWithText("Show recovery key").performScrollTo().performClick()
        assertEquals(1, authPrompts)
        composeTestRule.onNodeWithText(key).assertExists()
        composeTestRule.onNodeWithText("Copy key").assertExists()
        composeTestRule.onNodeWithText("Share key").assertExists()
    }

    protected fun waitForText(text: String) =
        composeTestRule.waitUntil(5_000) {
            composeTestRule.onAllNodes(hasText(text, substring = true)).fetchSemanticsNodes().isNotEmpty()
        }

    protected fun goals(session: TandemMobileSession) =
        runBlocking {
            session.planning
                .planningStore(BUDGET)!!
                .savingsGoals()
                .first()
                .map { it.name }
                .sorted()
        }
}
