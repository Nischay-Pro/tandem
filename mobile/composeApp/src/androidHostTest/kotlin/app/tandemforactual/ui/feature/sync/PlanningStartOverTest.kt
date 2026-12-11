package app.tandemforactual.ui.feature.sync

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import app.tandemforactual.api.client.BudgetCatalogItem
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.planning.DeviceFolderFiles
import app.tandemforactual.data.planning.DevicePlanningFolder
import app.tandemforactual.data.planning.PlanningFolderProblem
import app.tandemforactual.data.planning.SavingsGoal
import app.tandemforactual.ui.MemoryCredentialStore
import app.tandemforactual.ui.TestDatabases
import app.tandemforactual.ui.core.session.BackupSecrets
import app.tandemforactual.ui.core.session.LocalBackupSecrets
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.formatRecoveryKey
import app.tandemforactual.ui.core.session.planning.LocalPlanningFolders
import app.tandemforactual.ui.core.session.planning.PlanningFolderKind
import app.tandemforactual.ui.core.session.planning.PlanningFolders
import app.tandemforactual.ui.core.session.planning.PlanningStartOver
import app.tandemforactual.ui.core.session.planning.PlanningSyncAccess
import app.tandemforactual.ui.core.session.planning.PlanningSyncBackend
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
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PlanningStartOverTest {
    private class SharedFolder : DeviceFolderFiles {
        val files = linkedMapOf<String, ByteArray>()

        override fun problem(): PlanningFolderProblem? = null

        override fun names() = files.keys.toList()

        override fun downloaded(name: String) = true

        override fun startDownload(name: String) = Unit

        override fun read(name: String) = files[name]?.copyOf()

        var afterKeyWrite: (() -> Unit)? = null

        override fun write(
            name: String,
            bytes: ByteArray,
        ) {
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

    private fun device(): TandemMobileSession =
        TandemMobileSession(TandemApiClient(), databases.open(), { 1_000L }).apply {
            planning.syncAccess = PlanningSyncAccess(PlanningSyncBackend.FOLDER, folder = LOCATION, openFolder = folders.open)
            budgets = listOf(BudgetCatalogItem(BUDGET, "Home", isEncrypted = false))
        }

    private fun stuckDevice(goal: String): TandemMobileSession =
        device().also {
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
        show { SyncCenterServices(state, tablet, onRecoveryKey = {}, onSyncPreferences = {}) }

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
    fun turningPlanningSyncOnAsksToSaveTheRecoveryKey() {
        state.planningSyncBackend = PlanningSyncBackend.OFF
        val phone = device()
        show { SyncPreferencesScreen(state, phone, navigation, backgroundSyncSupported = false) }

        composeTestRule.onNodeWithText("Folder on this device").performScrollTo().performClick()
        waitForText("Save your recovery key")
        composeTestRule.onNodeWithText(formatRecoveryKey(phone.planning.keyring.recoveryKey(BUDGET))).assertExists()
        assertFalse(phone.planning.keyring.recoveryKeySaved(BUDGET))
        composeTestRule.onNodeWithText("I’ve saved it").performScrollTo().performClick()
        assertTrue(phone.planning.keyring.recoveryKeySaved(BUDGET))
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
        assertEquals(PlanningStartOver.DONE, runBlocking { tablet.planning.startOver(BUDGET) })
        val uploaded = folder.files.keys.toSet()
        show { SyncCenterServices(state, laptop, onRecoveryKey = {}, onSyncPreferences = {}) }

        composeTestRule.onNodeWithText("Start over without the recovery key").performClick()
        waitForText("Planning details synced so far are deleted")
        composeTestRule.onNodeWithText("Start over").performClick()
        waitForText("Another device already started over. Enter its recovery key.")
        assertEquals(uploaded, folder.files.keys.toSet())
        assertEquals(PlanningSyncStatus.NEEDS_RECOVERY_KEY, laptop.planning.syncStatus)
        runBlocking { laptop.planning.useRecoveryKey(BUDGET, tablet.planning.keyring.recoveryKey(BUDGET)) }
        assertEquals(listOf("Bike", "Car"), goals(laptop))
    }

    @Test
    fun aTimeoutAfterTheNewKeyIsStoredKeepsTheNewRecoveryKey() {
        syncedPhone()
        val tablet = stuckDevice("Car")
        val oldRecovery = tablet.planning.keyring.recoveryKey(BUDGET)
        folder.afterKeyWrite = {
            folder.afterKeyWrite = null
            throw java.io.IOException("timed out")
        }
        assertEquals(PlanningStartOver.FAILED, runBlocking { tablet.planning.startOver(BUDGET) })
        val newRecovery = tablet.planning.keyring.recoveryKey(BUDGET)
        assertFalse(newRecovery.contentEquals(oldRecovery))
        runBlocking { tablet.planning.sync(BUDGET) }
        assertEquals(PlanningSyncStatus.SYNCED, tablet.planning.syncStatus)
        assertFalse(tablet.planning.keyring.recoveryKeySaved(BUDGET))
        assertEquals(listOf("Car"), goals(tablet))
    }

    @Test
    fun leavingAfterTheServerTookTheNewKeyDoesntLoseIt() {
        val phone = syncedPhone()
        val tablet = stuckDevice("Car")
        val committed = CountDownLatch(1)
        val release = CountDownLatch(1)
        folder.afterKeyWrite = {
            folder.afterKeyWrite = null
            committed.countDown()
            release.await()
        }
        runBlocking {
            val job = CoroutineScope(Dispatchers.Default).launch { tablet.planning.startOver(BUDGET) }
            committed.await()
            job.cancel()
            release.countDown()
            job.join()
        }
        val newRecovery = tablet.planning.keyring.recoveryKey(BUDGET)
        runBlocking { tablet.planning.sync(BUDGET) }
        assertEquals(PlanningSyncStatus.SYNCED, tablet.planning.syncStatus)
        runBlocking { phone.planning.useRecoveryKey(BUDGET, newRecovery) }
        assertEquals(PlanningSyncStatus.SYNCED, phone.planning.syncStatus)
        assertEquals(listOf("Car", "House"), goals(phone))
    }

    private companion object {
        const val SESSION =
            """{"serverUrl":"https://actual.example","token":"t","deviceId":"d","principalId":"p","budgetIds":["budget-1"]}"""
        const val BUDGET = "budget-1"
        const val LOCATION = "content://tree/Tandem"
    }
}
