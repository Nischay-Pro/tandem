package app.tandemforactual.ui

import app.tandemforactual.ui.core.security.AppLockDelay
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.feature.auth.AppLockState
import app.tandemforactual.ui.feature.auth.appContentLocked
import app.tandemforactual.ui.feature.auth.deviceLockShown
import app.tandemforactual.ui.feature.auth.encryptedBudgetUnlockAccepted
import app.tandemforactual.ui.feature.auth.unlockWaitMillis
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
    fun wrongPasswordsWaitLongerAfterEachBlockOfFive() {
        kotlin.test.assertEquals(0L, unlockWaitMillis(4))
        kotlin.test.assertEquals(30_000L, unlockWaitMillis(5))
        kotlin.test.assertEquals(0L, unlockWaitMillis(6))
        kotlin.test.assertEquals(120_000L, unlockWaitMillis(10))
        kotlin.test.assertEquals(600_000L, unlockWaitMillis(15))
        kotlin.test.assertEquals(1_800_000L, unlockWaitMillis(40))
    }

    @Test
    fun theUnlockWaitSurvivesARestart() {
        val original =
            AppState().apply {
                unlockFailureCount = 5
                unlockRetryAtEpochMillis = 90_000L
            }
        val restored = AppState().apply { restorePersistentSettings(original.persistentSettings()) }
        kotlin.test.assertEquals(5, restored.unlockFailureCount)
        kotlin.test.assertEquals(90_000L, restored.unlockRetryAtEpochMillis)
    }

    @Test
    fun theDeviceLockHidesEveryScreenUntilItIsPassed() {
        val state =
            AppState().apply {
                selectedBudgetId = "budget"
                biometricLockEnabled = true
            }

        assertTrue(deviceLockShown(state, canAuthenticate = true, unlocked = false))
        assertTrue(appContentLocked(state, AppRoute.NEW_TRANSACTION, canAuthenticate = true, unlocked = false))
        assertTrue(appContentLocked(state, AppRoute.SWITCH_BUDGET, canAuthenticate = true, unlocked = false))
        assertFalse(appContentLocked(state, AppRoute.NEW_TRANSACTION, canAuthenticate = true, unlocked = true))
        assertFalse(appContentLocked(state, AppRoute.NEW_TRANSACTION, canAuthenticate = false, unlocked = false))
        state.biometricLockEnabled = false
        assertFalse(appContentLocked(state, AppRoute.HOME, canAuthenticate = true, unlocked = false))
    }

    @Test
    fun anEncryptedBudgetHidesItsScreensUntilItsPasswordIsEntered() {
        val state =
            AppState().apply {
                selectedBudgetId = "budget"
                selectedBudgetEncrypted = true
                biometricLockEnabled = true
            }

        assertTrue(appContentLocked(state, AppRoute.NEW_TRANSACTION, canAuthenticate = true, unlocked = true))
        assertTrue(
            appContentLocked(state, AppRoute.SWITCH_BUDGET, canAuthenticate = true, unlocked = false),
            "the app lock covers every page",
        )
        assertFalse(appContentLocked(state, AppRoute.SWITCH_BUDGET, canAuthenticate = true, unlocked = true))
        state.encryptedPassword = "secret"
        assertFalse(appContentLocked(state, AppRoute.NEW_TRANSACTION, canAuthenticate = true, unlocked = true))
        state.biometricLockEnabled = false
        assertFalse(appContentLocked(state, AppRoute.NEW_TRANSACTION, canAuthenticate = true, unlocked = false))
    }
}
