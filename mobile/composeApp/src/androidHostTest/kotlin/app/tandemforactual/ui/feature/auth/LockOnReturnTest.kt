package app.tandemforactual.ui.feature.auth

import androidx.compose.ui.test.junit4.v2.createComposeRule
import app.tandemforactual.ui.core.platform.AppPresence
import app.tandemforactual.ui.core.security.AppLockDelay
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import java.time.Duration
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.shadows.ShadowSystemClock

@RunWith(RobolectricTestRunner::class)
class LockOnReturnTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val presence = AppPresence()
    private val state =
        AppState().apply {
            selectedBudgetId = "budget"
            biometricLockEnabled = true
            appLockDelay = AppLockDelay.ONE_MINUTE
        }
    private var clock = 0L

    /** What each composition would have drawn while the app was on screen. */
    private val drawnLocked = mutableListOf<Boolean>()

    private fun show(lock: AppLockState) {
        composeTestRule.setContent {
            LockOnReturn(presence, state, lock)
            if (presence.onScreen) drawnLocked += locked(lock)
        }
        composeTestRule.runOnIdle { lock.unlock() }
        composeTestRule.runOnIdle { assertFalse(locked(lock)) }
    }

    private fun locked(lock: AppLockState) = appContentLocked(state, AppRoute.BUDGET, canAuthenticate = true, lock.unlocked)

    private fun returnAfter(
        millis: Long,
        whileAway: () -> Unit = {},
    ) {
        composeTestRule.runOnIdle {
            presence.update(onScreen = false)
            whileAway()
        }
        composeTestRule.runOnIdle {
            drawnLocked.clear()
            clock += millis
            presence.update(onScreen = true)
        }
        composeTestRule.waitForIdle()
    }

    @Test
    fun aReturnPastTheDelayIsLockedFromItsFirstFrame() {
        val lock = AppLockState { clock }
        show(lock)

        returnAfter(AppLockDelay.ONE_MINUTE.millis)

        assertTrue(drawnLocked.isNotEmpty())
        assertTrue(drawnLocked.all { it })
    }

    @Test
    fun anEncryptedBudgetIsLockedFromTheFirstFrameToo() {
        state.selectedBudgetEncrypted = true
        state.biometricLockEnabled = false
        state.encryptedPassword = "secret"
        show(AppLockState { clock })

        returnAfter(AppLockDelay.ONE_MINUTE.millis)

        assertTrue(drawnLocked.isNotEmpty())
        assertTrue(drawnLocked.all { it })
        assertEquals("", state.encryptedPassword)
    }

    @Test
    fun anUnlockThatEndsWhileAwayIsLockedOnReturn() {
        state.selectedBudgetEncrypted = true
        state.encryptedPassword = "secret"
        val lock = AppLockState { clock }
        show(lock)

        returnAfter(AppLockDelay.ONE_MINUTE.millis) {
            state.encryptedPassword = "secret"
            lock.unlock()
        }

        assertTrue(drawnLocked.isNotEmpty())
        assertTrue(drawnLocked.all { it })
        assertFalse(lock.unlocked)
        assertEquals("", state.encryptedPassword)
    }

    @Test
    fun aShortTripOutsideStaysUnlocked() {
        val lock = AppLockState { clock }
        show(lock)

        returnAfter(AppLockDelay.ONE_MINUTE.millis - 1)

        composeTestRule.runOnIdle { assertFalse(locked(lock)) }
    }

    @Test
    fun timeAsleepCountsTowardTheDelay() {
        val lock = AppLockState()
        lock.unlock()

        lock.onForegroundChanged(foreground = false, AppLockDelay.ONE_MINUTE.millis)
        ShadowSystemClock.simulateDeepSleep(Duration.ofHours(1))
        lock.onForegroundChanged(foreground = true, AppLockDelay.ONE_MINUTE.millis)

        assertFalse(lock.unlocked)
    }
}
