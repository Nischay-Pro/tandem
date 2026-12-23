package app.tandemforactual.ui

import app.tandemforactual.api.client.BudgetCatalogItem
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.ui.core.security.AppLockDelay
import app.tandemforactual.ui.core.session.SavedServer
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.feature.auth.AppLockState
import app.tandemforactual.ui.feature.auth.appContentLocked
import app.tandemforactual.ui.feature.auth.deviceLockShown
import app.tandemforactual.ui.feature.auth.encryptedBudgetUnlockAccepted
import app.tandemforactual.ui.feature.auth.holdsServerOrBudget
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AppLockStateTest {
    @Test
    fun startsLockedAndStaysUnlockedAfterABriefSwitch() {
        var elapsedMillis = 0L
        val lock = AppLockState { elapsedMillis }
        assertFalse(lock.unlocked)

        lock.unlock()
        lock.onForegroundChanged(false, AppLockDelay.ONE_MINUTE.millis)
        elapsedMillis += AppLockDelay.ONE_MINUTE.millis - 1
        lock.onForegroundChanged(true, AppLockDelay.ONE_MINUTE.millis)

        assertTrue(lock.unlocked)
    }

    @Test
    fun theChosenDelayDecidesWhenItLocksAgain() {
        var elapsedMillis = 0L
        val lock = AppLockState { elapsedMillis }
        lock.unlock()
        lock.onForegroundChanged(false, AppLockDelay.IMMEDIATELY.millis)
        lock.onForegroundChanged(true, AppLockDelay.IMMEDIATELY.millis)
        assertFalse(lock.unlocked)

        lock.unlock()
        lock.onForegroundChanged(false, AppLockDelay.FIFTEEN_MINUTES.millis)
        elapsedMillis += AppLockDelay.FIVE_MINUTES.millis
        lock.onForegroundChanged(true, AppLockDelay.FIFTEEN_MINUTES.millis)
        assertTrue(lock.unlocked)
    }

    @Test
    fun theLockDelayIsKeptWithTheOtherSettings() {
        val saved = AppState().apply { appLockDelay = AppLockDelay.FIVE_MINUTES }.persistentSettings()
        val restored = AppState().apply { restorePersistentSettings(saved) }
        kotlin.test.assertEquals(AppLockDelay.FIVE_MINUTES, restored.appLockDelay)
        val unknown = AppState().apply { restorePersistentSettings(mapOf("appLockDelay" to "SOON")) }
        kotlin.test.assertEquals(AppLockDelay.ONE_MINUTE, unknown.appLockDelay)
    }

    @Test
    fun locksAgainAfterTheMonotonicGracePeriodInTheBackground() {
        var elapsedMillis = 0L
        val lock = AppLockState { elapsedMillis }
        lock.unlock()

        lock.onForegroundChanged(false, AppLockDelay.ONE_MINUTE.millis)
        elapsedMillis += AppLockDelay.ONE_MINUTE.millis
        lock.onForegroundChanged(true, AppLockDelay.ONE_MINUTE.millis)

        assertFalse(lock.unlocked)
    }

    @Test
    fun aShortTripIsOverOnceTheAppIsBack() {
        var elapsedMillis = 0L
        val lock = AppLockState { elapsedMillis }
        lock.unlock()
        lock.onForegroundChanged(false, AppLockDelay.ONE_MINUTE.millis)
        lock.onForegroundChanged(true, AppLockDelay.ONE_MINUTE.millis)

        elapsedMillis += AppLockDelay.ONE_MINUTE.millis
        lock.onForegroundChanged(true, AppLockDelay.ONE_MINUTE.millis)

        assertTrue(lock.unlocked)
    }

    @Test
    fun everyReturnPastTheDelayCountsAsALockEvenWhenNeverUnlockedHere() {
        var elapsedMillis = 0L
        val lock = AppLockState { elapsedMillis }

        lock.onForegroundChanged(false, AppLockDelay.ONE_MINUTE.millis)
        elapsedMillis += AppLockDelay.ONE_MINUTE.millis - 1
        lock.onForegroundChanged(true, AppLockDelay.ONE_MINUTE.millis)
        kotlin.test.assertEquals(0, lock.timeoutLocks)

        lock.onForegroundChanged(false, AppLockDelay.ONE_MINUTE.millis)
        elapsedMillis += AppLockDelay.ONE_MINUTE.millis
        lock.onForegroundChanged(true, AppLockDelay.ONE_MINUTE.millis)

        assertFalse(lock.unlocked)
        kotlin.test.assertEquals(1, lock.timeoutLocks)
    }

    @Test
    fun aRejectedSyncNeverUnlocksAnEncryptedBudget() {
        assertTrue(encryptedBudgetUnlockAccepted(syncSucceeded = true, serverReachable = true, offlineCheck = null))
        assertFalse(encryptedBudgetUnlockAccepted(syncSucceeded = false, serverReachable = true, offlineCheck = true))
        assertTrue(encryptedBudgetUnlockAccepted(syncSucceeded = false, serverReachable = false, offlineCheck = true))
        assertFalse(encryptedBudgetUnlockAccepted(syncSucceeded = false, serverReachable = false, offlineCheck = false))
        assertFalse(encryptedBudgetUnlockAccepted(syncSucceeded = false, serverReachable = false, offlineCheck = null))
    }

    @Test
    fun theDeviceLockHidesEveryScreenUntilItIsPassed() {
        val state =
            AppState().apply {
                selectedBudgetId = "budget"
                biometricLockEnabled = true
            }

        assertTrue(deviceLockShown(state, canAuthenticate = true, unlocked = false, holdsData = true))
        assertTrue(appContentLocked(state, AppRoute.NEW_TRANSACTION, canAuthenticate = true, unlocked = false, holdsData = true))
        assertTrue(appContentLocked(state, AppRoute.SWITCH_BUDGET, canAuthenticate = true, unlocked = false, holdsData = true))
        assertFalse(appContentLocked(state, AppRoute.NEW_TRANSACTION, canAuthenticate = true, unlocked = true, holdsData = true))
        assertFalse(appContentLocked(state, AppRoute.NEW_TRANSACTION, canAuthenticate = false, unlocked = false, holdsData = true))
        state.biometricLockEnabled = false
        assertFalse(appContentLocked(state, AppRoute.HOME, canAuthenticate = true, unlocked = false, holdsData = true))
    }

    @Test
    fun theDeviceLockWaitsWhileNeitherAServerNorABudgetIsOnTheDevice() {
        val state = AppState().apply { biometricLockEnabled = true }
        val session = TandemMobileSession(TandemApiClient(), null, { 0L })

        assertTrue(holdsServerOrBudget(state, session, startupLoaded = true), "the settings aren't read yet")
        state.settingsStorageReady = true
        assertTrue(holdsServerOrBudget(state, session, startupLoaded = false), "the sign-in and copies aren't read yet")
        assertFalse(holdsServerOrBudget(state, session, startupLoaded = true))
        assertFalse(deviceLockShown(state, canAuthenticate = true, unlocked = false, holdsData = false))
        assertFalse(appContentLocked(state, AppRoute.WELCOME, canAuthenticate = true, unlocked = false, holdsData = false))
        state.selectedBudgetId = "budget"
        assertTrue(holdsServerOrBudget(state, session, startupLoaded = true))
        state.selectedBudgetId = ""
        session.isCredentialStored = true
        assertTrue(holdsServerOrBudget(state, session, startupLoaded = true))
        session.isCredentialStored = false
        session.savedServers = listOf(SavedServer("https://actual.example.com", "", "", emptyList()))
        assertTrue(holdsServerOrBudget(state, session, startupLoaded = true))
        session.savedServers = emptyList()
        session.cachedBudgets = listOf(BudgetCatalogItem("copy", "Copy", false))
        assertTrue(holdsServerOrBudget(state, session, startupLoaded = true), "a copy on the device is listed by the chooser")
        session.cachedBudgets = emptyList()
        state.cachedBudgetCatalogJson = "[]"
        assertFalse(holdsServerOrBudget(state, session, startupLoaded = true), "the last copy was removed")
        state.cachedBudgetCatalogJson = """[{"budgetId":"copy","name":"Copy","isEncrypted":false}]"""
        assertTrue(holdsServerOrBudget(state, session, startupLoaded = true))
        state.cachedBudgetCatalogJson = "not json"
        assertTrue(holdsServerOrBudget(state, session, startupLoaded = true), "an unreadable list keeps the lock on")
    }

    @Test
    fun anEncryptedBudgetHidesItsScreensUntilItsPasswordIsEntered() {
        val state =
            AppState().apply {
                selectedBudgetId = "budget"
                selectedBudgetEncrypted = true
                biometricLockEnabled = true
            }

        assertTrue(appContentLocked(state, AppRoute.NEW_TRANSACTION, canAuthenticate = true, unlocked = true, holdsData = true))
        assertTrue(
            appContentLocked(state, AppRoute.SWITCH_BUDGET, canAuthenticate = true, unlocked = false, holdsData = true),
            "the app lock covers every page",
        )
        assertFalse(appContentLocked(state, AppRoute.SWITCH_BUDGET, canAuthenticate = true, unlocked = true, holdsData = true))
        state.encryptedPassword = "secret"
        assertFalse(appContentLocked(state, AppRoute.NEW_TRANSACTION, canAuthenticate = true, unlocked = true, holdsData = true))
        state.biometricLockEnabled = false
        assertFalse(appContentLocked(state, AppRoute.NEW_TRANSACTION, canAuthenticate = true, unlocked = false, holdsData = true))
    }
}
