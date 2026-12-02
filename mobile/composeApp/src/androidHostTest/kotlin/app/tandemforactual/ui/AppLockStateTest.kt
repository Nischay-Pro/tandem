package app.tandemforactual.ui

import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.feature.auth.APP_LOCK_GRACE_MILLIS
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
        lock.onForegroundChanged(false)
        elapsedMillis += APP_LOCK_GRACE_MILLIS - 1
        lock.onForegroundChanged(true)

        assertTrue(lock.unlocked)
    }

    @Test
    fun locksAgainAfterTheMonotonicGracePeriodInTheBackground() {
        var elapsedMillis = 0L
        val lock = AppLockState { elapsedMillis }
        lock.unlock()

        lock.onForegroundChanged(false)
        elapsedMillis += APP_LOCK_GRACE_MILLIS
        lock.onForegroundChanged(true)

        assertFalse(lock.unlocked)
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

        assertFalse(deviceLockShown(state, canAuthenticate = true, unlocked = false))
        assertTrue(appContentLocked(state, AppRoute.NEW_TRANSACTION, canAuthenticate = true, unlocked = true))
        assertFalse(appContentLocked(state, AppRoute.SWITCH_BUDGET, canAuthenticate = true, unlocked = false))
        state.encryptedPassword = "secret"
        assertFalse(appContentLocked(state, AppRoute.NEW_TRANSACTION, canAuthenticate = true, unlocked = false))
    }
}
