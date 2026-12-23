package app.tandemforactual.ui.feature.sync

import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.tandemforactual.api.client.BudgetCatalogItem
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
import app.tandemforactual.ui.BUDGET
import app.tandemforactual.ui.MemoryCredentialStore
import app.tandemforactual.ui.core.session.PlanningKeyring
import app.tandemforactual.ui.core.session.StartOverMark
import app.tandemforactual.ui.core.session.formatRecoveryKey
import app.tandemforactual.ui.core.session.planning.PlanningKeyReplacement
import app.tandemforactual.ui.core.session.planning.PlanningKeyStatus
import app.tandemforactual.ui.core.session.planning.PlanningStartOver
import app.tandemforactual.ui.core.session.planning.RecoveryKeyEntry
import app.tandemforactual.ui.core.session.planning.replaceKeysToStartOver
import app.tandemforactual.ui.core.state.PlanningSyncStatus
import app.tandemforactual.ui.core.ui.FirstSyncRecoveryKeyPrompt
import app.tandemforactual.ui.core.ui.PlanningStartOverAction
import app.tandemforactual.ui.core.ui.rememberPlanningStartOver
import java.util.concurrent.CountDownLatch
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
internal class PlanningStartOverRecoveryTest : PlanningStartOverFixture() {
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
        waitForText("Synced planning details are deleted. This device keeps its own. Other devices need the new key.")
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
}
