package app.tandemforactual.ui.core.platform

import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.store.AppPreferencesStore
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.ReadingOnly
import app.tandemforactual.data.store.attentionCount
import app.tandemforactual.data.store.sharedBudgetId
import app.tandemforactual.ui.core.APP_ICON_BADGE_PREFERENCE
import app.tandemforactual.ui.core.BIOMETRIC_LOCK_ENABLED_KEY
import app.tandemforactual.ui.core.SELECTED_BUDGET_ENCRYPTED_KEY
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import platform.UserNotifications.UNUserNotificationCenter

private val badgeScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

/** How many transactions in the open budget want attention; none while the badge is off, app lock is on or it's encrypted. */
internal suspend fun appIconBadgeCount(database: TandemDatabase): Int {
    val preferences = AppPreferencesStore(database).read()
    val on = preferences[APP_ICON_BADGE_PREFERENCE]?.toBooleanStrictOrNull() == true
    val closed =
        preferences[BIOMETRIC_LOCK_ENABLED_KEY]?.toBooleanStrictOrNull() == true ||
            preferences[SELECTED_BUDGET_ENCRYPTED_KEY]?.toBooleanStrictOrNull() == true
    if (!on || closed) return 0
    val budgetId = sharedBudgetId(preferences) ?: return 0
    return attentionCount(LocalBudgetRepository(database, writeLock = ReadingOnly) { 0L }, budgetId)
}

/** Sets the app icon's count from this device's copy of the open budget, after a sync or when Tandem leaves the screen. */
internal suspend fun updateIosAppIconBadge() {
    val count = runCatching { appIconBadgeCount(iosTandemDatabase) }.getOrDefault(0)
    UNUserNotificationCenter.currentNotificationCenter().setBadgeCount(count.toLong(), withCompletionHandler = null)
}

/** [updateIosAppIconBadge] for Swift, which doesn't wait for it. */
fun refreshIosAppIconBadge() {
    badgeScope.launch { updateIosAppIconBadge() }
}
