package app.tandemforactual.ui.feature.sync

import androidx.compose.foundation.layout.Column
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.api.client.planningTransport
import app.tandemforactual.api.client.restoreStoredSession
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.planning.SavingsGoal
import app.tandemforactual.data.store.UnlockedWriteLock
import app.tandemforactual.ui.BUDGET
import app.tandemforactual.ui.LOCATION
import app.tandemforactual.ui.MemoryCredentialStore
import app.tandemforactual.ui.SESSION
import app.tandemforactual.ui.core.session.PlanningKeyring
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.formatRecoveryKey
import app.tandemforactual.ui.core.session.planning.BackgroundPlanningBudget
import app.tandemforactual.ui.core.session.planning.BackgroundPlanningSync
import app.tandemforactual.ui.core.session.planning.PlanningStartOver
import app.tandemforactual.ui.core.session.planning.PlanningSyncAccess
import app.tandemforactual.ui.core.session.planning.PlanningSyncBackend
import app.tandemforactual.ui.core.state.PlanningSyncStatus
import app.tandemforactual.ui.core.ui.FirstSyncRecoveryKeyPrompt
import app.tandemforactual.ui.core.ui.PlanningStartOverAction
import app.tandemforactual.ui.core.ui.rememberPlanningStartOver
import app.tandemforactual.ui.feature.budget.SyncPreferencesScreen
import app.tandemforactual.ui.feature.settings.PlanningRecoveryKeyRows
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.DurationUnit
import kotlin.time.toDuration
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
internal class PlanningStartOverTest : PlanningStartOverFixture() {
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
        waitForText("Synced planning details are deleted. This device keeps its own. Other devices need the new key.")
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
        composeTestRule.onNodeWithText("Biometric unlock isn’t available. Check your screen lock.", substring = true).assertExists()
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
        waitForText("Synced planning details are deleted. This device keeps its own. Other devices need the new key.")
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
        waitForText("Synced planning details are deleted. This device keeps its own. Other devices need the new key.")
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
        waitForText("Synced planning details are deleted. This device keeps its own. Other devices need the new key.")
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
        waitForText("Synced planning details are deleted. This device keeps its own. Other devices need the new key.")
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
        waitForText("Synced planning details are deleted. This device keeps its own. Other devices need the new key.")
        composeTestRule.onNodeWithText("Start over").performClick()
        waitForText("This device can open the planning details, so nothing was deleted.")
        assertEquals(PlanningSyncStatus.SYNCED, tablet.planning.syncStatus)
        assertTrue(folder.files.keys.containsAll(before))
        composeTestRule.onNodeWithContentDescription("Dismiss message").performClick()
        composeTestRule.waitForIdle()
        composeTestRule
            .onNodeWithText(
                "This device can open the planning details, so nothing was deleted.",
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

    private companion object {
        const val UNFINISHED = "An earlier start over hasn’t finished. Sync, then try again."
    }
}
