@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.core.state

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

internal enum class AppStartupDestination {
    WAIT,
    CACHED_BUDGET,
    BUDGET_CHOOSER,
    WELCOME,
}

internal fun resolveAppStartupDestination(
    cacheDiscoveryComplete: Boolean,
    hasCachedBudget: Boolean,
    preferencesReady: Boolean,
    preferencesFailed: Boolean,
    sessionRestoreComplete: Boolean,
    isAuthenticated: Boolean,
): AppStartupDestination {
    if (!cacheDiscoveryComplete || !(preferencesReady || preferencesFailed)) return AppStartupDestination.WAIT
    if (hasCachedBudget) return AppStartupDestination.CACHED_BUDGET
    if (!sessionRestoreComplete) return AppStartupDestination.WAIT
    return if (isAuthenticated) AppStartupDestination.BUDGET_CHOOSER else AppStartupDestination.WELCOME
}

internal const val AUTOMATIC_SYNC_COOLDOWN_MS = 30 * MILLIS_PER_SECOND
