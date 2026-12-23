@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.auth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.tandemforactual.ui.core.platform.AppPresence
import app.tandemforactual.ui.core.platform.elapsedMillisSinceBoot
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.decodeCachedBudgetCatalog

/** Locks as the app returns after longer than the chosen delay, before a frame can show what was open. */
@Composable
internal fun LockOnReturn(
    presence: AppPresence,
    state: AppState,
    lockState: AppLockState,
) {
    DisposableEffect(presence, state, lockState) {
        val follow: (Boolean) -> Unit = { onScreen ->
            val locks = lockState.timeoutLocks
            lockState.onForegroundChanged(onScreen, state.appLockDelay.millis)
            if (lockState.timeoutLocks != locks && state.selectedBudgetEncrypted) state.encryptedPassword = ""
        }
        follow(presence.onScreen)
        val stop = presence.listen(follow)
        onDispose { stop() }
    }
}

internal class AppLockState(
    private val monotonicMillis: () -> Long = ::elapsedMillisSinceBoot,
) {
    var unlocked by mutableStateOf(false)
        private set

    /** Counts every return past the delay, even when already locked, so an unlock made elsewhere is dropped too. */
    var timeoutLocks by mutableIntStateOf(0)
        private set
    private var backgroundedAt by mutableLongStateOf(-1L)

    /** Locks again on return once the app has been away for [delayMillis]. */
    fun onForegroundChanged(
        foreground: Boolean,
        delayMillis: Long,
    ) {
        if (!foreground) {
            backgroundedAt = monotonicMillis()
            return
        }
        if (backgroundedAt >= 0 && monotonicMillis() - backgroundedAt >= delayMillis) {
            unlocked = false
            timeoutLocks += 1
        }
        backgroundedAt = -1L
    }

    /** An unlock can end after the app was left, so it doesn't change how long the app has been away. */
    fun unlock() {
        unlocked = true
    }

    /** Whether the app locked again after [lock], the [timeoutLocks] an unlock was started for. */
    fun lockedSince(lock: Int): Boolean = lock != timeoutLocks

    /** Opens the app for a device prompt started for [lock], unless it locked again before the answer came. */
    fun unlockFor(
        lock: Int,
        promptLeavesApp: Boolean,
    ) {
        if (promptLeavesApp || !lockedSince(lock)) unlock()
    }
}

internal fun encryptedBudgetUnlockAccepted(
    syncSucceeded: Boolean,
    serverReachable: Boolean,
    offlineCheck: Boolean?,
): Boolean = syncSucceeded || (!serverReachable && offlineCheck == true)

/**
 * Whether the app lock isn't passed yet: on, the device can check it and something is on the device to protect. Where an
 * encrypted budget asks for its own password, that shows instead, and passing it counts for both.
 */
internal fun deviceLockShown(
    state: AppState,
    canAuthenticate: Boolean,
    unlocked: Boolean,
    holdsData: Boolean,
): Boolean = state.biometricLockEnabled && canAuthenticate && !unlocked && holdsData

/**
 * Whether a server or a budget is on this device, a copy of one too. It's true until the settings, the sign-in and the
 * copies are read ([startupLoaded]), so the lock never opens early.
 */
internal fun holdsServerOrBudget(
    state: AppState,
    session: TandemMobileSession,
    startupLoaded: Boolean,
): Boolean =
    !state.settingsStorageReady ||
        !startupLoaded ||
        state.selectedBudgetId.isNotBlank() ||
        session.isCredentialStored ||
        session.savedServers.isNotEmpty() ||
        session.cachedBudgets.isNotEmpty() ||
        state.cachedBudgetCatalogJson.holdsBudgets()

/** Whether a lock screen covers [route], so nothing behind it may be drawn, read aloud, focused or opened. */
internal fun appContentLocked(
    state: AppState,
    route: AppRoute,
    canAuthenticate: Boolean,
    unlocked: Boolean,
    holdsData: Boolean,
): Boolean = needsEncryptedBudgetUnlock(state, route) || deviceLockShown(state, canAuthenticate, unlocked, holdsData)

internal fun needsEncryptedBudgetUnlock(
    state: AppState,
    route: AppRoute,
): Boolean =
    state.selectedBudgetEncrypted &&
        state.selectedBudgetId.isNotBlank() &&
        state.encryptedPassword.isBlank() &&
        route !in ENCRYPTED_UNLOCK_EXEMPT_ROUTES

private val ENCRYPTED_UNLOCK_EXEMPT_ROUTES =
    setOf(
        AppRoute.WELCOME,
        AppRoute.SERVER_ADDRESS,
        AppRoute.SIGN_IN,
        AppRoute.BUDGET_CHOOSER,
        AppRoute.SWITCH_BUDGET,
        AppRoute.BUDGET_UNLOCK,
        AppRoute.FIRST_SYNC,
    )

/** Whether the saved catalog of budget copies lists one, or can't be read, so the lock stays on. */
private fun String.holdsBudgets(): Boolean = isNotBlank() && (decodeCachedBudgetCatalog(this).isNotEmpty() || trim() != "[]")
