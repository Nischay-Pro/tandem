@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.core.state

import app.tandemforactual.ui.core.MILLIS_PER_MINUTE
import app.tandemforactual.ui.core.MILLIS_PER_SECOND

internal fun shouldTriggerAutomaticSync(
    isBudgetVisible: Boolean,
    isAuthenticated: Boolean,
    syncOnOpen: Boolean,
    budgetId: String,
    isSyncing: Boolean,
    encryptedBudgetNeedsPassword: Boolean,
    hasEncryptionPassword: Boolean,
    lastAutomaticSyncAtEpochMillis: Long?,
    nowEpochMillis: Long,
): Boolean {
    val budgetReady = isBudgetVisible && isAuthenticated && budgetId.isNotBlank()
    val canStart = syncOnOpen && !isSyncing && (!encryptedBudgetNeedsPassword || hasEncryptionPassword)
    if (!budgetReady || !canStart) return false
    val lastSyncAt = lastAutomaticSyncAtEpochMillis ?: return true
    return nowEpochMillis < lastSyncAt || nowEpochMillis - lastSyncAt >= AUTOMATIC_SYNC_COOLDOWN_MS
}

internal fun shouldTriggerAutomaticSyncForRouteEntry(
    previousRoute: AppRoute,
    currentRoute: AppRoute,
): Boolean =
    currentRoute == AppRoute.BUDGET &&
        previousRoute in
        setOf(
            AppRoute.BUDGET,
            AppRoute.BUDGET_CHOOSER,
            AppRoute.STARTUP,
            AppRoute.WELCOME,
        )

/** Whether changes saved on this device can be sent now, whatever the sync-on-open setting says. */
internal fun canSendUnsentWork(
    isAuthenticated: Boolean,
    budgetId: String,
    readOnly: Boolean,
    encryptedBudgetNeedsPassword: Boolean,
    hasEncryptionPassword: Boolean,
): Boolean = isAuthenticated && budgetId.isNotBlank() && !readOnly && (!encryptedBudgetNeedsPassword || hasEncryptionPassword)

/** The wait before each try to send unsent changes: short at first, doubling after every try, up to a few minutes. */
internal fun unsentWorkRetryDelayMillis(attempt: Int): Long =
    (UNSENT_WORK_FIRST_RETRY_MS shl attempt.coerceIn(0, UNSENT_WORK_MAX_DOUBLINGS)).coerceAtMost(UNSENT_WORK_MAX_RETRY_MS)

internal enum class AppStartupDestination {
    WAIT,
    CACHED_BUDGET,
    BUDGET_CHOOSER,
    WELCOME,
}

/**
 * Where the app opens. It waits for the app's settings: unread, a device that finished setup looks new, its budget
 * isn't known to be this sign-in's, and it would go through setup again.
 */
internal fun resolveAppStartupDestination(
    cacheDiscoveryComplete: Boolean,
    hasCachedBudget: Boolean,
    preferencesReady: Boolean,
    sessionRestoreComplete: Boolean,
    isAuthenticated: Boolean,
): AppStartupDestination {
    if (!cacheDiscoveryComplete || !preferencesReady) return AppStartupDestination.WAIT
    if (hasCachedBudget) return AppStartupDestination.CACHED_BUDGET
    if (!sessionRestoreComplete) return AppStartupDestination.WAIT
    return if (isAuthenticated) AppStartupDestination.BUDGET_CHOOSER else AppStartupDestination.WELCOME
}

/** The wait before reading the app's settings again after a failed read: short at first, doubling, up to a few seconds. */
internal fun settingsReadRetryDelayMillis(failures: Int): Long =
    (SETTINGS_READ_FIRST_RETRY_MS shl (failures - 1).coerceIn(0, SETTINGS_READ_MAX_DOUBLINGS)).coerceAtMost(SETTINGS_READ_MAX_RETRY_MS)

internal const val AUTOMATIC_SYNC_COOLDOWN_MS = 30 * MILLIS_PER_SECOND

private const val UNSENT_WORK_FIRST_RETRY_MS = 2 * MILLIS_PER_SECOND
private const val UNSENT_WORK_MAX_RETRY_MS = 5 * MILLIS_PER_MINUTE
private const val UNSENT_WORK_MAX_DOUBLINGS = 8

private const val SETTINGS_READ_FIRST_RETRY_MS = 250L
private const val SETTINGS_READ_MAX_RETRY_MS = 5 * MILLIS_PER_SECOND
private const val SETTINGS_READ_MAX_DOUBLINGS = 5
