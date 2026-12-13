package app.tandemforactual.ui.feature.sync

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import app.tandemforactual.api.client.BudgetCatalogItem
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.api.client.planningTransport
import app.tandemforactual.api.client.restoreStoredSession
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.planning.DeviceFolderFiles
import app.tandemforactual.data.planning.DevicePlanningFolder
import app.tandemforactual.data.planning.PlanningCipher
import app.tandemforactual.data.planning.PlanningFolderProblem
import app.tandemforactual.data.planning.PlanningKeyWrapping
import app.tandemforactual.data.planning.PlanningKeys
import app.tandemforactual.data.planning.PlanningMessagePage
import app.tandemforactual.data.planning.PlanningStartOverRefusal
import app.tandemforactual.data.planning.PlanningStartOverRefused
import app.tandemforactual.data.planning.PlanningSync
import app.tandemforactual.data.planning.PlanningTransport
import app.tandemforactual.data.planning.SavingsGoal
import app.tandemforactual.data.planning.SealedPlanningMessage
import app.tandemforactual.data.planning.WrappedPlanningKey
import app.tandemforactual.data.planning.savingsGoals
import app.tandemforactual.data.store.UnlockedWriteLock
import app.tandemforactual.ui.MemoryCredentialStore
import app.tandemforactual.ui.TestDatabases
import app.tandemforactual.ui.core.security.DeviceAuthResult
import app.tandemforactual.ui.core.security.DeviceAuthenticator
import app.tandemforactual.ui.core.security.LocalDeviceAuthenticator
import app.tandemforactual.ui.core.session.BackupSecrets
import app.tandemforactual.ui.core.session.LocalBackupSecrets
import app.tandemforactual.ui.core.session.PlanningKeyring
import app.tandemforactual.ui.core.session.StartOverMark
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.formatRecoveryKey
import app.tandemforactual.ui.core.session.planning.BackgroundPlanningBudget
import app.tandemforactual.ui.core.session.planning.BackgroundPlanningSync
import app.tandemforactual.ui.core.session.planning.LocalPlanningFolders
import app.tandemforactual.ui.core.session.planning.PlanningFolderKind
import app.tandemforactual.ui.core.session.planning.PlanningFolders
import app.tandemforactual.ui.core.session.planning.PlanningKeyReplacement
import app.tandemforactual.ui.core.session.planning.PlanningKeyStatus
import app.tandemforactual.ui.core.session.planning.PlanningStartOver
import app.tandemforactual.ui.core.session.planning.PlanningSyncAccess
import app.tandemforactual.ui.core.session.planning.PlanningSyncBackend
import app.tandemforactual.ui.core.session.planning.RecoveryKeyEntry
import app.tandemforactual.ui.core.session.planning.replaceKeysToStartOver
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.PlanningSyncStatus
import app.tandemforactual.ui.core.ui.FirstSyncRecoveryKeyPrompt
import app.tandemforactual.ui.core.ui.PlanningStartOverAction
import app.tandemforactual.ui.core.ui.rememberPlanningStartOver
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.feature.budget.SyncPreferencesScreen
import app.tandemforactual.ui.feature.settings.PlanningRecoveryKeyRows
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import java.util.concurrent.CountDownLatch
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.DurationUnit
import kotlin.time.toDuration
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PlanningStartOverTest {
    private class SharedFolder : DeviceFolderFiles {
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

    private val folder = SharedFolder()
    private val folders =
        PlanningFolders(PlanningFolderKind.DEVICE, open = { DevicePlanningFolder(folder) }) { onPicked -> { onPicked(LOCATION, "Tandem") } }
    private val secrets = BackupSecrets(MemoryCredentialStore(), MemoryCredentialStore("secret"))
    private val state =
        AppState().apply {
            selectedBudgetId = BUDGET
            settingsStorageReady = true
        }
    private val navigation =
        AppNavigation(open = {}, reset = {}, replaceTop = {}, newTransaction = {}, selectTab = {}, back = {}, backToList = {})

    private var serverOnline = true
    private var serverEncrypted = false
    private var serverBudget = BUDGET

    private fun actualServer(): TandemApiClient {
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

    private fun device(
        database: TandemDatabase = databases.open(),
        keys: MemoryCredentialStore? = null,
    ): TandemMobileSession =
        TandemMobileSession(actualServer(), database, { 1_000L }).apply {
            planning.syncAccess = PlanningSyncAccess(PlanningSyncBackend.FOLDER, folder = LOCATION, openFolder = folders.open)
            keys?.let { planning.keyring = PlanningKeyring(it) }
        }

    private fun goAwayAfterNextKeyRead() {
        folder.afterKeyRead = {
            folder.afterKeyRead = null
            folder.unavailable = PlanningFolderProblem.ACCESS_LOST
        }
    }

    private fun timeOutAfterNextKeyWrite() {
        folder.afterKeyWrite = {
            folder.afterKeyWrite = null
            folder.unavailable = PlanningFolderProblem.ACCESS_LOST
            throw java.io.IOException("timed out")
        }
    }

    private fun oldKeyFilesGone() =
        folder.files.keys
            .filter { !it.endsWith(".key") }
            .all { it.split('-')[3] == sharedKeyId().take(8) }

    private fun sharedKeyId(): String =
        Json
            .parseToJsonElement(folder.files.getValue(folder.files.keys.single { it.endsWith(".key") }).decodeToString())
            .jsonObject
            .getValue("keyId")
            .jsonPrimitive
            .content

    private fun stuckDevice(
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

    private fun syncedPhone(): TandemMobileSession =
        device().also {
            runBlocking {
                it.planning.saveSavingsGoal(BUDGET, SavingsGoal("House", "House", 1_000_000, "EUR"))
                it.planning.sync(BUDGET)
            }
        }

    private var authPrompts = 0

    private val authenticator =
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

    private fun show(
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

    private fun revealBehindTheAppLock(key: String) {
        composeTestRule.onNodeWithText(key).assertDoesNotExist()
        composeTestRule.onNodeWithText("Copy key").assertDoesNotExist()
        composeTestRule.onNodeWithText("Share key").assertDoesNotExist()
        composeTestRule.onNodeWithText("Show recovery key").performScrollTo().performClick()
        assertEquals(1, authPrompts)
        composeTestRule.onNodeWithText(key).assertExists()
        composeTestRule.onNodeWithText("Copy key").assertExists()
        composeTestRule.onNodeWithText("Share key").assertExists()
    }

    private fun waitForText(text: String) =
        composeTestRule.waitUntil(5_000) {
            composeTestRule.onAllNodes(hasText(text, substring = true)).fetchSemanticsNodes().isNotEmpty()
        }

    private fun goals(session: TandemMobileSession) =
        runBlocking {
            session.planning
                .planningStore(BUDGET)!!
                .savingsGoals()
                .first()
                .map { it.name }
                .sorted()
        }

    @Test
    fun aDeviceWithoutTheRecoveryKeyStartsOverAfterConfirmingAndSavesTheNewKey() {
        val phone = device()
        runBlocking {
            phone.planning.saveSavingsGoal(BUDGET, SavingsGoal("h", "House", 1_000_000, "EUR"))
            phone.planning.sync(BUDGET)
        }
        val tablet = device()
        runBlocking {
            tablet.planning.saveSavingsGoal(BUDGET, SavingsGoal("c", "Car", 900_000, "EUR"))
            tablet.planning.sync(BUDGET)
        }
        assertEquals(PlanningSyncStatus.NEEDS_RECOVERY_KEY, tablet.planning.syncStatus)
        show { SyncCenterServices(state, tablet, onRecoveryKey = {}, onSyncPreferences = {}, onReceiptPhotos = {}, onBudgetPassword = {}) }

        composeTestRule.onNodeWithText("Start over without the recovery key").performClick()
        waitForText("Planning details synced so far are deleted")
        composeTestRule.onNodeWithText("Start over").performClick()
        composeTestRule.waitUntil(10_000) { tablet.planning.syncStatus == PlanningSyncStatus.SYNCED }
        waitForText("Save your recovery key")
        val newKey = tablet.planning.keyring.recoveryKey(BUDGET)
        composeTestRule.onNodeWithText(formatRecoveryKey(newKey)).assertExists()
        composeTestRule.onNodeWithText("Copy key").assertExists()
        composeTestRule.onNodeWithText("Share key").assertExists()
        composeTestRule.onNodeWithText("I’ve saved it").performScrollTo().performClick()
        assertTrue(tablet.planning.keyring.recoveryKeySaved(BUDGET))
        assertEquals(listOf("Car"), goals(tablet))

        runBlocking { phone.planning.sync(BUDGET) }
        assertEquals(PlanningSyncStatus.NEEDS_RECOVERY_KEY, phone.planning.syncStatus)
        runBlocking { phone.planning.useRecoveryKey(BUDGET, newKey) }
        assertEquals(PlanningSyncStatus.SYNCED, phone.planning.syncStatus)
        runBlocking { tablet.planning.sync(BUDGET) }
        assertEquals(listOf("Car", "House"), goals(phone))
        assertEquals(listOf("Car", "House"), goals(tablet))
    }

    @Test
    fun aDeviceJoiningAnotherIsNeverAskedToSaveAKeyThatOpensNothing() {
        syncedPhone()
        state.planningSyncBackend = PlanningSyncBackend.OFF
        val tablet = device()
        show {
            Column {
                SyncPreferencesScreen(state, tablet, navigation, backgroundSyncSupported = false)
                FirstSyncRecoveryKeyPrompt(state, tablet)
            }
        }

        composeTestRule.onNodeWithText("Folder on this device").performScrollTo().performClick()
        runBlocking { tablet.planning.sync(BUDGET) }
        assertEquals(PlanningSyncStatus.NEEDS_RECOVERY_KEY, tablet.planning.syncStatus)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Save your recovery key").assertDoesNotExist()
        assertTrue(tablet.planning.keyring.takeRecoveryKeyPrompt(BUDGET))
    }

    @Test
    fun settingsRemindsToSaveTheRecoveryKeyUntilItIsSaved() {
        val phone = device()
        show { Column { PlanningRecoveryKeyRows(state, phone) } }

        composeTestRule.onNodeWithText("Save your recovery key").performClick()
        waitForText("I’ve saved it")
        composeTestRule.onNodeWithText("I’ve saved it").performScrollTo().performClick()
        composeTestRule.waitUntil(5_000) {
            composeTestRule.onAllNodes(hasText("Save your recovery key")).fetchSemanticsNodes().isEmpty()
        }
        assertTrue(phone.planning.keyring.recoveryKeySaved(BUDGET))
        composeTestRule.onNodeWithText("Start over without the recovery key").assertDoesNotExist()
    }

    @Test
    fun theFirstSuccessfulSyncAsksOnceToSaveTheRecoveryKey() {
        val phone = device()
        show { FirstSyncRecoveryKeyPrompt(state, phone) }
        runBlocking { phone.planning.sync(BUDGET) }
        assertEquals(PlanningSyncStatus.SYNCED, phone.planning.syncStatus)

        waitForText("Save your recovery key")
        composeTestRule.onNodeWithText(formatRecoveryKey(phone.planning.keyring.recoveryKey(BUDGET))).assertExists()
        composeTestRule.onNodeWithText("I’ve saved it").performScrollTo().performClick()
        assertTrue(phone.planning.keyring.recoveryKeySaved(BUDGET))
        assertFalse(phone.planning.keyring.takeRecoveryKeyPrompt(BUDGET))
    }

    @Test
    fun theFirstSyncPromptShowsTheKeyOnlyAfterTheAppLockCheck() {
        state.biometricLockEnabled = true
        val phone = device()
        show { FirstSyncRecoveryKeyPrompt(state, phone) }
        runBlocking { phone.planning.sync(BUDGET) }

        waitForText("Save your recovery key")
        revealBehindTheAppLock(formatRecoveryKey(phone.planning.keyring.recoveryKey(BUDGET)))
    }

    @Test
    fun withTheAppLockOnButNoCheckPossibleTheKeyNeverShows() {
        state.biometricLockEnabled = true
        val phone = device()
        show(deviceAuthenticator = null) { FirstSyncRecoveryKeyPrompt(state, phone) }
        runBlocking { phone.planning.sync(BUDGET) }

        waitForText("Save your recovery key")
        composeTestRule.onNodeWithText("Show recovery key").performScrollTo().performClick()
        composeTestRule.onNodeWithText("Biometric unlock isn’t available right now", substring = true).assertExists()
        composeTestRule.onNodeWithText(formatRecoveryKey(phone.planning.keyring.recoveryKey(BUDGET))).assertDoesNotExist()
        composeTestRule.onNodeWithText("Copy key").assertDoesNotExist()
    }

    @Test
    fun theNewKeyAfterStartingOverShowsOnlyAfterTheAppLockCheck() {
        state.biometricLockEnabled = true
        syncedPhone()
        val tablet = stuckDevice("Car")
        show { SyncCenterServices(state, tablet, onRecoveryKey = {}, onSyncPreferences = {}, onReceiptPhotos = {}, onBudgetPassword = {}) }

        composeTestRule.onNodeWithText("Start over without the recovery key").performClick()
        waitForText("Planning details synced so far are deleted")
        composeTestRule.onNodeWithText("Start over").performClick()
        waitForText("Save your recovery key")
        revealBehindTheAppLock(formatRecoveryKey(tablet.planning.keyring.recoveryKey(BUDGET)))
    }

    @Test
    fun syncCenterOffersStartingOverAnEncryptedBudgetStuckOnItsKey() {
        state.selectedBudgetEncrypted = true
        syncedPhone()
        val tablet = stuckDevice("Car")
        show { SyncCenterServices(state, tablet, onRecoveryKey = {}, onSyncPreferences = {}, onReceiptPhotos = {}, onBudgetPassword = {}) }

        composeTestRule.onNodeWithText("Start over without the recovery key").assertExists()
    }

    @Test
    fun anEncryptedBudgetIsNeverAskedForARecoveryKey() {
        state.selectedBudgetEncrypted = true
        val phone = device()
        show { FirstSyncRecoveryKeyPrompt(state, phone) }
        runBlocking { phone.planning.sync(BUDGET) }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Save your recovery key").assertDoesNotExist()
        assertTrue(phone.planning.keyring.takeRecoveryKeyPrompt(BUDGET))
    }

    @Test
    fun aServerWithoutResetShowsTheUpdateNoticeInsteadOfStartOver() {
        val http =
            HttpClient(
                MockEngine {
                    respond(
                        """{"features":["planning-messages","planning-key"]}""",
                        HttpStatusCode.OK,
                        headersOf("Content-Type", "application/json"),
                    )
                },
            )
        val api = TandemApiClient(http = http)
        runBlocking {
            api.restoreStoredSession(SESSION)
            api.planningTransport(BUDGET)
        }
        val phone =
            TandemMobileSession(api, databases.open(), { 1_000L }).apply {
                planning.syncAccess =
                    PlanningSyncAccess(PlanningSyncBackend.GATEWAY)
            }
        show { PlanningStartOverAction(rememberPlanningStartOver(phone, BUDGET)) }

        waitForText("Update your Tandem server to start over.")
        composeTestRule.onNodeWithText("Start over without the recovery key").assertDoesNotExist()
    }

    @Test
    fun aDeviceThatFellBehindIsToldAnotherDeviceAlreadyStartedOver() {
        syncedPhone()
        val tablet = stuckDevice("Car")
        val laptop = stuckDevice("Bike")
        assertEquals(PlanningStartOver.DONE, runBlocking { tablet.planning.startOver.start(BUDGET) })
        val uploaded = folder.files.keys.toSet()
        show { SyncCenterServices(state, laptop, onRecoveryKey = {}, onSyncPreferences = {}, onReceiptPhotos = {}, onBudgetPassword = {}) }

        composeTestRule.onNodeWithText("Start over without the recovery key").performClick()
        waitForText("Planning details synced so far are deleted")
        composeTestRule.onNodeWithText("Start over").performClick()
        waitForText("Another device already started over. Enter its recovery key.")
        composeTestRule.onNodeWithText("Start over without the recovery key").assertDoesNotExist()
        assertEquals(PlanningStartOver.FAILED, runBlocking { laptop.planning.startOver.start(BUDGET) })
        assertEquals(uploaded, folder.files.keys.toSet())
        assertEquals(PlanningSyncStatus.NEEDS_RECOVERY_KEY, laptop.planning.syncStatus)
        runBlocking { laptop.planning.useRecoveryKey(BUDGET, tablet.planning.keyring.recoveryKey(BUDGET)) }
        assertEquals(listOf("Bike", "Car"), goals(laptop))
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Another device already started over. Enter its recovery key.").assertDoesNotExist()
    }

    @Test
    fun anotherDevicesStartOverStaysWhileThisDeviceIsStuckOnItsKey() {
        syncedPhone()
        val tablet = stuckDevice("Car")
        val laptop = stuckDevice("Bike")
        assertEquals(PlanningStartOver.DONE, runBlocking { tablet.planning.startOver.start(BUDGET) })
        show { SyncCenterServices(state, laptop, onRecoveryKey = {}, onSyncPreferences = {}, onReceiptPhotos = {}, onBudgetPassword = {}) }

        composeTestRule.onNodeWithText("Start over without the recovery key").performClick()
        waitForText("Planning details synced so far are deleted")
        goAwayAfterNextKeyRead()
        composeTestRule.onNodeWithText("Start over").performClick()
        waitForText("Another device already started over. Enter its recovery key.")
        folder.unavailable = null
        runBlocking { laptop.planning.sync(BUDGET) }
        assertEquals(PlanningSyncStatus.NEEDS_RECOVERY_KEY, laptop.planning.syncStatus)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Another device already started over. Enter its recovery key.").assertExists()
    }

    @Test
    fun settingsDropsAnotherDevicesStartOverOnceItsKeyIsEntered() {
        syncedPhone()
        val tablet = stuckDevice("Car")
        val laptop = stuckDevice("Bike")
        assertEquals(PlanningStartOver.DONE, runBlocking { tablet.planning.startOver.start(BUDGET) })
        show { Column { PlanningRecoveryKeyRows(state, laptop) } }

        composeTestRule.onNodeWithText("Start over without the recovery key").performClick()
        waitForText("Planning details synced so far are deleted")
        composeTestRule.onNodeWithText("Start over").performClick()
        waitForText("Another device already started over. Enter its recovery key.")
        composeTestRule.runOnIdle { laptop.planning.keyStatus.synced("other-budget") }
        composeTestRule.onNodeWithText("Another device already started over. Enter its recovery key.").assertExists()
        runBlocking { laptop.planning.useRecoveryKey(BUDGET, tablet.planning.keyring.recoveryKey(BUDGET)) }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Another device already started over. Enter its recovery key.").assertDoesNotExist()
    }

    @Test
    fun aDeviceThatCanOpenTheKeyAfterAllIsToldSo() {
        val phone = syncedPhone()
        val tablet = stuckDevice("Car")
        tablet.planning.keyring.setRecoveryKey(BUDGET, phone.planning.keyring.recoveryKey(BUDGET))
        val before = folder.files.keys.toSet()
        show { SyncCenterServices(state, tablet, onRecoveryKey = {}, onSyncPreferences = {}, onReceiptPhotos = {}, onBudgetPassword = {}) }

        composeTestRule.onNodeWithText("Start over without the recovery key").performClick()
        waitForText("Planning details synced so far are deleted")
        composeTestRule.onNodeWithText("Start over").performClick()
        waitForText("This device can open the synced planning details after all, so nothing was deleted.")
        assertEquals(PlanningSyncStatus.SYNCED, tablet.planning.syncStatus)
        assertTrue(folder.files.keys.containsAll(before))
        composeTestRule.onNodeWithContentDescription("Dismiss message").performClick()
        composeTestRule.waitForIdle()
        composeTestRule
            .onNodeWithText(
                "This device can open the synced planning details after all, so nothing was deleted.",
            ).assertDoesNotExist()
    }

    @Test
    fun anUnfinishedStartOverMessageStaysUntilThisBudgetSettlesIt() {
        val tablet = deviceWithUnfinishedStartOver()
        composeTestRule.runOnIdle { tablet.planning.keyStatus.synced("other-budget") }
        composeTestRule.onNodeWithText(UNFINISHED).assertExists()

        folder.unavailable = null
        runBlocking { tablet.planning.sync(BUDGET) }
        assertNull(tablet.planning.keyring.pendingStartOver(BUDGET))
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText(UNFINISHED).assertDoesNotExist()
    }

    @Test
    fun anUnfinishedStartOverMessageGoesWhenASyncPutsTheOldKeyBack() {
        val oldKeys = mutableMapOf<String, ByteArray>()
        val tablet = deviceWithUnfinishedStartOver(beforeStart = { oldKeys += folder.files.filterKeys { it.endsWith(".key") } })
        folder.files.keys
            .filter { it.endsWith(".key") }
            .forEach { folder.files.remove(it) }
        folder.files += oldKeys
        folder.unavailable = null
        runBlocking { tablet.planning.sync(BUDGET) }
        assertEquals(PlanningSyncStatus.NEEDS_RECOVERY_KEY, tablet.planning.syncStatus)
        assertNull(tablet.planning.keyring.pendingStartOver(BUDGET))
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText(UNFINISHED).assertDoesNotExist()
    }

    @Test
    fun anUnfinishedStartOverMessageGoesWhenBackgroundSyncSettlesIt() {
        val keys = MemoryCredentialStore()
        val database = databases.open()
        deviceWithUnfinishedStartOver(database = database, keys = keys)
        folder.unavailable = null
        val background = BackgroundPlanningSync(keys, { null }, folders.open, 30.toDuration(DurationUnit.SECONDS), { 1_000L })
        val choice = mapOf(PlanningSyncBackend.KEY to "FOLDER", PlanningSyncBackend.FOLDER_KEY to LOCATION)
        runBlocking {
            background.run(
                BackgroundPlanningBudget(TandemApiClient(), database, BUDGET, encrypted = false),
                choice,
                UnlockedWriteLock,
            )
        }
        assertNull(PlanningKeyring(keys).pendingStartOver(BUDGET))
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText(UNFINISHED).assertDoesNotExist()
    }

    @Test
    fun anUnfinishedStartOverMessageGoesWhenASyncIsCancelledAfterSettlingIt() {
        val tablet = deviceWithUnfinishedStartOver()
        folder.unavailable = null
        folder.afterKeyRead = {
            if (tablet.planning.keyring.pendingStartOver(BUDGET) == null) {
                folder.afterKeyRead = null
                throw CancellationException("gone")
            }
        }
        assertTrue(runCatching { runBlocking { tablet.planning.sync(BUDGET) } }.exceptionOrNull() is CancellationException)
        assertNull(tablet.planning.keyring.pendingStartOver(BUDGET))
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText(UNFINISHED).assertDoesNotExist()
    }

    @Test
    fun anUnfinishedStartOverMessageCanBeDismissed() {
        deviceWithUnfinishedStartOver()
        composeTestRule.onNodeWithContentDescription("Dismiss message").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText(UNFINISHED).assertDoesNotExist()
    }

    private fun deviceWithUnfinishedStartOver(
        database: TandemDatabase = databases.open(),
        keys: MemoryCredentialStore? = null,
        beforeStart: () -> Unit = {},
    ): TandemMobileSession {
        syncedPhone()
        val tablet = stuckDevice("Car", database, keys)
        beforeStart()
        timeOutAfterNextKeyWrite()
        assertEquals(PlanningStartOver.FAILED, runBlocking { tablet.planning.startOver.start(BUDGET) })
        show { Column { PlanningRecoveryKeyRows(state, tablet) } }
        composeTestRule.onNodeWithText("Planning recovery key").performClick()
        composeTestRule.onNodeWithText("Lost a device? Replace this key").performScrollTo().performClick()
        composeTestRule.onNodeWithText("Replace the key").performClick()
        waitForText(UNFINISHED)
        return tablet
    }

    @Test
    fun anEncryptedBudgetNeverStartsOver() {
        syncedPhone()
        val tablet = stuckDevice("Car")
        val before = folder.files.mapValues { it.value.decodeToString() }
        serverEncrypted = true
        assertEquals(PlanningStartOver.FAILED, runBlocking { tablet.planning.startOver.start(BUDGET) })
        assertEquals(before, folder.files.mapValues { it.value.decodeToString() })
    }

    @Test
    fun startingOverNeedsAFreshAnswerFromTheServer() {
        syncedPhone()
        val tablet = stuckDevice("Car")
        tablet.cachedBudgets = listOf(BudgetCatalogItem(BUDGET, "Home", isEncrypted = false))
        tablet.budgets = tablet.cachedBudgets
        val before = folder.files.mapValues { it.value.decodeToString() }
        serverOnline = false
        assertEquals(PlanningStartOver.NEEDS_SERVER, runBlocking { tablet.planning.startOver.start(BUDGET) })
        serverOnline = true
        serverBudget = "another-budget"
        assertEquals(PlanningStartOver.NEEDS_SERVER, runBlocking { tablet.planning.startOver.start(BUDGET) })
        assertEquals(before, folder.files.mapValues { it.value.decodeToString() })

        show { PlanningStartOverAction(rememberPlanningStartOver(tablet, BUDGET)) }
        composeTestRule.onNodeWithText("Start over without the recovery key").performClick()
        waitForText("Planning details synced so far are deleted")
        composeTestRule.onNodeWithText("Start over").performClick()
        waitForText("Connect to your server to start over.")
    }

    @Test
    fun aTimeoutAfterTheServerTookTheNewKeyKeepsItAndAsksToSaveIt() {
        syncedPhone()
        val tablet = stuckDevice("Car")
        val oldRecovery = tablet.planning.keyring.recoveryKey(BUDGET)
        show { FirstSyncRecoveryKeyPrompt(state, tablet) }
        folder.afterKeyWrite = {
            folder.afterKeyWrite = null
            throw java.io.IOException("timed out")
        }
        assertEquals(PlanningStartOver.FAILED, runBlocking { tablet.planning.startOver.start(BUDGET) })
        val newRecovery = tablet.planning.keyring.recoveryKey(BUDGET)
        assertFalse(newRecovery.contentEquals(oldRecovery))
        assertEquals(PlanningSyncStatus.SYNCED, tablet.planning.syncStatus)
        assertNull(tablet.planning.keyring.pendingStartOver(BUDGET))
        assertNull(tablet.planning.keyring.previousRecoveryKey(BUDGET))
        assertEquals(listOf("Car"), goals(tablet))
        assertEquals(
            setOf(sharedKeyId().take(8)),
            folder.files.keys
                .filter { !it.endsWith(".key") }
                .map { it.split('-')[3] }
                .toSet(),
        )
        waitForText("Save your recovery key")
        composeTestRule.onNodeWithText(formatRecoveryKey(newRecovery)).assertExists()
    }

    @Test
    fun aTimeoutBeforeTheServerTookTheNewKeyPutsTheOldOneBack() {
        syncedPhone()
        val tablet = stuckDevice("Car")
        val oldRecovery = tablet.planning.keyring.recoveryKey(BUDGET)
        val sharedBefore = sharedKeyId()
        show { FirstSyncRecoveryKeyPrompt(state, tablet) }
        folder.beforeKeyWrite = {
            folder.beforeKeyWrite = null
            throw java.io.IOException("timed out")
        }
        assertEquals(PlanningStartOver.FAILED, runBlocking { tablet.planning.startOver.start(BUDGET) })
        assertEquals(sharedBefore, sharedKeyId())
        assertContentEquals(oldRecovery, tablet.planning.keyring.recoveryKey(BUDGET))
        assertNull(tablet.planning.keyring.pendingStartOver(BUDGET))
        assertNull(tablet.planning.keyring.previousRecoveryKey(BUDGET))
        assertEquals(PlanningSyncStatus.NEEDS_RECOVERY_KEY, tablet.planning.syncStatus)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Save your recovery key").assertDoesNotExist()
    }

    @Test
    fun leavingAfterTheRequestIsSentStillFinishesStartingOver() {
        val phone = syncedPhone()
        val tablet = stuckDevice("Car")
        val sent = CountDownLatch(1)
        val release = CountDownLatch(1)
        folder.afterKeyWrite = {
            folder.afterKeyWrite = null
            sent.countDown()
            release.await()
        }
        runBlocking {
            val job = CoroutineScope(Dispatchers.Default).launch { tablet.planning.startOver.start(BUDGET) }
            sent.await()
            job.cancel()
            release.countDown()
            job.join()
        }
        val keyring = tablet.planning.keyring
        assertEquals(sharedKeyId(), PlanningKeys.keyId(keyring.key(BUDGET)))
        assertNull(keyring.pendingStartOver(BUDGET))
        assertNull(keyring.previousRecoveryKey(BUDGET))
        assertFalse(keyring.takeRecoveryKeyPrompt(BUDGET))
        val newRecovery = keyring.recoveryKey(BUDGET)
        runBlocking { tablet.planning.sync(BUDGET) }
        assertEquals(PlanningSyncStatus.SYNCED, tablet.planning.syncStatus)
        runBlocking { phone.planning.useRecoveryKey(BUDGET, newRecovery) }
        assertEquals(PlanningSyncStatus.SYNCED, phone.planning.syncStatus)
        assertEquals(listOf("Car", "House"), goals(phone))
    }

    @Test
    fun aDeviceToldAnotherStartedOverStaysToldAfterARestart() {
        syncedPhone()
        val tablet = stuckDevice("Car")
        val laptopDatabase = databases.open()
        val laptopKeys = MemoryCredentialStore()
        val laptop = device(laptopDatabase, laptopKeys)
        runBlocking { laptop.planning.sync(BUDGET) }
        assertEquals(PlanningStartOver.DONE, runBlocking { tablet.planning.startOver.start(BUDGET) })
        val uploaded = folder.files.keys.toSet()

        goAwayAfterNextKeyRead()
        assertEquals(PlanningStartOver.CHANGED_ELSEWHERE, runBlocking { laptop.planning.startOver.start(BUDGET) })
        assertEquals(PlanningSyncStatus.FOLDER_ACCESS_LOST, laptop.planning.syncStatus)
        folder.unavailable = null

        val restarted = device(laptopDatabase, laptopKeys)
        runBlocking { restarted.planning.sync(BUDGET) }
        assertEquals(PlanningSyncStatus.NEEDS_RECOVERY_KEY, restarted.planning.syncStatus)
        show { PlanningStartOverAction(rememberPlanningStartOver(restarted, BUDGET)) }
        composeTestRule.onNodeWithText("Start over without the recovery key").assertDoesNotExist()
        assertEquals(PlanningStartOver.FAILED, runBlocking { restarted.planning.startOver.start(BUDGET) })
        assertEquals(uploaded, folder.files.keys.toSet())
    }

    @Test
    fun oldKeysTypedInAfterACutShortStartOverLoseNothing() {
        val phone = syncedPhone()
        val tabletDatabase = databases.open()
        val tabletKeys = MemoryCredentialStore()
        val tablet = device(tabletDatabase, tabletKeys)
        runBlocking {
            tablet.planning.saveSavingsGoal(BUDGET, SavingsGoal("Car", "Car", 1_000, "EUR"))
            tablet.planning.sync(BUDGET)
        }
        val oldRecovery = tablet.planning.keyring.recoveryKey(BUDGET)
        timeOutAfterNextKeyWrite()
        assertEquals(PlanningStartOver.FAILED, runBlocking { tablet.planning.startOver.start(BUDGET) })
        val newRecovery = tablet.planning.keyring.recoveryKey(BUDGET)

        val restarted = device(tabletDatabase, tabletKeys)
        assertEquals(RecoveryKeyEntry.UNCHECKED, runBlocking { restarted.planning.useRecoveryKey(BUDGET, oldRecovery) })
        assertContentEquals(newRecovery, restarted.planning.keyring.recoveryKey(BUDGET))
        assertNotNull(restarted.planning.keyring.pendingStartOver(BUDGET))
        folder.unavailable = null

        assertEquals(RecoveryKeyEntry.WRONG, runBlocking { restarted.planning.useRecoveryKey(BUDGET, oldRecovery) })
        assertEquals(RecoveryKeyEntry.WRONG, runBlocking { restarted.planning.useRecoveryKey(BUDGET, ByteArray(32) { 4 }) })
        assertContentEquals(newRecovery, restarted.planning.keyring.recoveryKey(BUDGET))
        assertNull(restarted.planning.keyring.previousRecoveryKey(BUDGET))
        assertTrue(oldKeyFilesGone())
        runBlocking { restarted.planning.sync(BUDGET) }
        assertEquals(PlanningSyncStatus.SYNCED, restarted.planning.syncStatus)
        assertEquals(RecoveryKeyEntry.USED, runBlocking { phone.planning.useRecoveryKey(BUDGET, newRecovery) })
        assertEquals(listOf("Car", "House"), goals(phone))
    }

    @Test
    fun keysTypedInWhileTheyCantBeCheckedChangeNothing() {
        val phone = syncedPhone()
        val real = phone.planning.keyring.recoveryKey(BUDGET)
        folder.unavailable = PlanningFolderProblem.ACCESS_LOST
        assertEquals(RecoveryKeyEntry.UNCHECKED, runBlocking { phone.planning.useRecoveryKey(BUDGET, ByteArray(32) { 5 }) })
        assertEquals(RecoveryKeyEntry.UNCHECKED, runBlocking { phone.planning.useRecoveryKey(BUDGET, ByteArray(32) { 6 }) })
        assertContentEquals(real, phone.planning.keyring.recoveryKey(BUDGET))
        assertNull(phone.planning.keyring.previousRecoveryKey(BUDGET))
        folder.unavailable = null
        runBlocking { phone.planning.sync(BUDGET) }
        assertEquals(PlanningSyncStatus.SYNCED, phone.planning.syncStatus)
    }

    @Test
    fun aWrongKeyTypedWhileASyncRunsWaitsAndChangesNothing() {
        val phone = syncedPhone()
        val real = phone.planning.keyring.recoveryKey(BUDGET)
        val reading = CountDownLatch(1)
        val release = CountDownLatch(1)
        folder.afterKeyRead = {
            folder.afterKeyRead = null
            reading.countDown()
            release.await()
        }
        val entry =
            runBlocking {
                val scope = CoroutineScope(Dispatchers.Default)
                val syncing = scope.launch { phone.planning.sync(BUDGET) }
                reading.await()
                val typing = scope.async { phone.planning.useRecoveryKey(BUDGET, ByteArray(32) { 7 }) }
                release.countDown()
                syncing.join()
                typing.await()
            }
        assertEquals(RecoveryKeyEntry.WRONG, entry)
        assertContentEquals(real, phone.planning.keyring.recoveryKey(BUDGET))
        assertEquals(PlanningSyncStatus.SYNCED, phone.planning.syncStatus)
    }

    @Test
    fun replacingTheKeyFailingAfterAWrongKeyKeepsAWorkingOne() {
        val phone = syncedPhone()
        val tablet = device()
        assertEquals(
            RecoveryKeyEntry.USED,
            runBlocking { tablet.planning.useRecoveryKey(BUDGET, phone.planning.keyring.recoveryKey(BUDGET)) },
        )
        assertEquals(PlanningSyncStatus.SYNCED, tablet.planning.syncStatus)
        assertEquals(RecoveryKeyEntry.WRONG, runBlocking { tablet.planning.useRecoveryKey(BUDGET, ByteArray(32) { 8 }) })
        folder.afterKeyWrite = {
            folder.afterKeyWrite = null
            throw java.io.IOException("timed out")
        }
        assertEquals(PlanningKeyReplacement.FAILED, runBlocking { tablet.planning.replacePlanningKey(BUDGET) })
        runBlocking { tablet.planning.sync(BUDGET) }
        assertEquals(PlanningSyncStatus.SYNCED, tablet.planning.syncStatus)
        assertNull(tablet.planning.keyring.previousRecoveryKey(BUDGET))
        val working = tablet.planning.keyring.recoveryKey(BUDGET)
        runBlocking { phone.planning.sync(BUDGET) }
        assertEquals(RecoveryKeyEntry.USED, runBlocking { phone.planning.useRecoveryKey(BUDGET, working) })
    }

    @Test
    fun aKeyFileNotThereYetDoesntDropTheFallback() {
        val phone = syncedPhone()
        val fallback = ByteArray(32) { 9 }
        phone.planning.keyring.setPreviousRecoveryKey(BUDGET, fallback)
        folder.files.keys
            .filter { it.endsWith(".key") }
            .forEach { folder.files.remove(it) }
        runBlocking { phone.planning.sync(BUDGET) }
        assertContentEquals(fallback, phone.planning.keyring.previousRecoveryKey(BUDGET))
        runBlocking { phone.planning.sync(BUDGET) }
        assertEquals(PlanningSyncStatus.SYNCED, phone.planning.syncStatus)
        assertNull(phone.planning.keyring.previousRecoveryKey(BUDGET))
    }

    @Test
    fun startingOverAgainFinishesTheStartOverCutShort() {
        syncedPhone()
        val tablet = stuckDevice("Car")
        timeOutAfterNextKeyWrite()
        assertEquals(PlanningStartOver.FAILED, runBlocking { tablet.planning.startOver.start(BUDGET) })
        val firstRecovery = tablet.planning.keyring.recoveryKey(BUDGET)
        assertFalse(oldKeyFilesGone())
        folder.unavailable = null

        assertEquals(PlanningStartOver.DONE, runBlocking { tablet.planning.startOver.start(BUDGET) })
        assertContentEquals(firstRecovery, tablet.planning.keyring.recoveryKey(BUDGET))
        assertNull(tablet.planning.keyring.pendingStartOver(BUDGET))
        assertTrue(oldKeyFilesGone())
        assertEquals(PlanningSyncStatus.SYNCED, tablet.planning.syncStatus)
    }

    @Test
    fun aRefusalThatDoesntNameTheKeyBlocksStartingOverEvenAfterARestart() {
        val keys = MemoryCredentialStore()
        val keyring = PlanningKeyring(keys)
        val shared = PlanningKeys.wrap(PlanningCipher.newKey(), PlanningCipher.newKey(), BUDGET, PlanningKeyWrapping.RECOVERY_KEY)
        val transport =
            object : PlanningTransport {
                override suspend fun key() = shared

                override suspend fun putKey(
                    key: WrappedPlanningKey,
                    expectedKeyId: String?,
                ) = false

                override suspend fun resetKey(
                    key: WrappedPlanningKey,
                    expectedKeyId: String?,
                ) = PlanningStartOverRefused(PlanningStartOverRefusal.CHANGED, null)

                override suspend fun dropOtherKeys() = Unit

                override suspend fun messages(after: Long) = PlanningMessagePage(emptyList(), after, false, 0)

                override suspend fun send(messages: List<SealedPlanningMessage>) = Unit
            }
        val sync = PlanningSync(databases.open().planningRecordDao(), BUDGET, transport) { 1_000L }
        val oldRecovery = keyring.recoveryKey(BUDGET)
        assertEquals(PlanningStartOver.CHANGED_ELSEWHERE, runBlocking { replaceKeysToStartOver(keyring, sync, BUDGET, shared.keyId) })
        assertContentEquals(oldRecovery, keyring.recoveryKey(BUDGET))
        val status = PlanningKeyStatus().apply { couldNotUnwrap(BUDGET, "another-device-key") }
        assertFalse(status.canStartOver(BUDGET, keyring))
        assertFalse(status.canStartOver(BUDGET, PlanningKeyring(keys)))
    }

    @Test
    fun aRefusedKeyIsLearnedFromTheNextSyncAndOnlyANewerKeyOffersStartOverAgain() {
        val phone = syncedPhone()
        val tablet = stuckDevice("Car")
        tablet.planning.keyring.setStartOverMark(BUDGET, StartOverMark.Refused(null))
        assertFalse(tablet.planning.startOver.canStart(BUDGET))
        runBlocking { tablet.planning.sync(BUDGET) }
        val learned = tablet.planning.keyring.startOverMark(BUDGET)
        assertEquals(sharedKeyId(), (learned as StartOverMark.Refused).keyId)
        assertFalse(tablet.planning.startOver.canStart(BUDGET))

        assertEquals(PlanningKeyReplacement.REPLACED, runBlocking { phone.planning.replacePlanningKey(BUDGET) })
        runBlocking { tablet.planning.sync(BUDGET) }
        assertTrue(tablet.planning.startOver.canStart(BUDGET))
    }

    @Test
    fun aStartOverStaysPendingWhileThereIsNoSharedKeyToTellBy() {
        syncedPhone()
        val tablet = stuckDevice("Car")
        timeOutAfterNextKeyWrite()
        assertEquals(PlanningStartOver.FAILED, runBlocking { tablet.planning.startOver.start(BUDGET) })
        val newRecovery = tablet.planning.keyring.recoveryKey(BUDGET)
        val pending = tablet.planning.keyring.pendingStartOver(BUDGET)
        folder.files.keys
            .filter { it.endsWith(".key") }
            .forEach { folder.files.remove(it) }
        folder.unavailable = null
        assertEquals(RecoveryKeyEntry.UNCHECKED, runBlocking { tablet.planning.useRecoveryKey(BUDGET, ByteArray(32) { 3 }) })
        assertEquals(pending, tablet.planning.keyring.pendingStartOver(BUDGET))
        assertContentEquals(newRecovery, tablet.planning.keyring.recoveryKey(BUDGET))
    }

    @Test
    fun aStartOverThatNeverSentItsRequestPutsTheOldKeyBackAtOnce() {
        syncedPhone()
        val tablet = stuckDevice("Car")
        val oldRecovery = tablet.planning.keyring.recoveryKey(BUDGET)
        folder.afterKeyRead = {
            folder.afterKeyRead = null
            folder.unavailable = PlanningFolderProblem.ACCESS_LOST
            throw java.io.IOException("offline")
        }
        assertEquals(PlanningStartOver.FAILED, runBlocking { tablet.planning.startOver.start(BUDGET) })
        folder.files.keys
            .filter { it.endsWith(".key") }
            .forEach { folder.files.remove(it) }
        folder.unavailable = null

        runBlocking { tablet.planning.sync(BUDGET) }
        assertEquals(PlanningSyncStatus.SYNCED, tablet.planning.syncStatus)
        runBlocking { tablet.planning.sync(BUDGET) }
        assertEquals(PlanningSyncStatus.SYNCED, tablet.planning.syncStatus)
        assertNull(tablet.planning.keyring.pendingStartOver(BUDGET))
        assertContentEquals(oldRecovery, tablet.planning.keyring.recoveryKey(BUDGET))
    }

    private companion object {
        const val UNFINISHED = "An earlier start over hasn’t finished. Sync planning details, then try again."

        const val SESSION =
            """{"serverUrl":"https://actual.example","token":"t","deviceId":"d","principalId":"p","budgetIds":["budget-1"]}"""
        const val BUDGET = "budget-1"
        const val LOCATION = "content://tree/Tandem"
    }
}
