package app.tandemforactual.ui.feature.auth

import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.v2.createComposeRule
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.ui.core.platform.AppPresence
import app.tandemforactual.ui.core.security.AppLockDelay
import app.tandemforactual.ui.core.security.DeviceAuthResult
import app.tandemforactual.ui.core.security.DeviceAuthenticator
import app.tandemforactual.ui.core.session.EncryptedBudgetVault
import app.tandemforactual.ui.core.session.LockedVault
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.bindEncryptedBudgetDatabase
import app.tandemforactual.ui.core.session.newDatabase
import app.tandemforactual.ui.core.session.stopWork
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import java.time.Duration
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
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

    private fun locked(lock: AppLockState) =
        appContentLocked(state, AppRoute.BUDGET, canAuthenticate = true, unlocked = lock.unlocked, holdsData = true)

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
    fun aDeviceLockAnswerAfterTheNextLockIsIgnoredUnlessItsScreenWasOutsideTheApp() {
        val session = TandemMobileSession(TandemApiClient(), null, { 1_000L })
        val tries =
            listOf(
                Triple(AppLockDelay.ONE_MINUTE.millis, false, false),
                Triple(1L, false, true),
                Triple(AppLockDelay.ONE_MINUTE.millis, true, true),
            )
        var shown by mutableStateOf(0)
        val locks = tries.map { AppLockState { clock } }
        val prompts = tries.map { HeldPrompt(it.second) }
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                key(shown) {
                    AppLockGate(state, session, AppRoute.BUDGET, prompts[shown], locks[shown], appInForeground = true, onChooseBudget = {
                    }, startupLoaded = true)
                }
            }
        }
        tries.forEachIndexed { index, (away, _, opens) ->
            composeTestRule.runOnIdle { shown = index }
            composeTestRule.runOnIdle {
                locks[index].onForegroundChanged(foreground = false, AppLockDelay.ONE_MINUTE.millis)
                clock += away
                locks[index].onForegroundChanged(foreground = true, AppLockDelay.ONE_MINUTE.millis)
                prompts[index].answer(DeviceAuthResult.SUCCESS)
                assertEquals(opens, locks[index].unlocked)
            }
        }
    }

    @Test
    fun theNextLockForgetsWhatWasTypedAndOpened() {
        val main = newDatabase()
        val saved = newDatabase()
        var keyForgotten = false
        val vault =
            object : EncryptedBudgetVault by LockedVault {
                override fun forgetKey(budgetId: String) {
                    keyForgotten = true
                }
            }
        val session = TandemMobileSession(TandemApiClient(), main, { 1_000L }, budgetVault = vault)
        val lock = AppLockState { clock }
        val form = EncryptedBudgetUnlockForm(hasStoredPassword = false, rememberWithBiometrics = false, error = null)
        composeTestRule.setContent { DropUnlockAtLock(session, "budget", lock, form, EncryptedBudgetUnlockProgress()) }
        composeTestRule.waitForIdle()
        runBlocking { session.bindEncryptedBudgetDatabase("budget", saved) }
        form.password = "typed"

        composeTestRule.runOnIdle {
            lock.onForegroundChanged(foreground = false, AppLockDelay.ONE_MINUTE.millis)
            clock += AppLockDelay.ONE_MINUTE.millis
            lock.onForegroundChanged(foreground = true, AppLockDelay.ONE_MINUTE.millis)
        }

        composeTestRule.waitUntil(5_000) { composeTestRule.runOnIdle { keyForgotten } }
        assertNull(session.boundEncryptedBudgetId)
        assertEquals("", form.password)
        runBlocking { session.stopWork() }
        main.close()
        saved.close()
    }

    private class HeldPrompt(
        override val promptLeavesApp: Boolean,
    ) : DeviceAuthenticator {
        lateinit var answer: (DeviceAuthResult) -> Unit

        override fun isAvailable() = true

        override fun authenticate(
            title: String,
            onResult: (DeviceAuthResult) -> Unit,
        ) {
            answer = onResult
        }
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
