package app.tandemforactual.ui.core.watch

import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.store.AppPreferencesStore
import app.tandemforactual.data.store.WatchSettings
import app.tandemforactual.data.store.sharedBudgetId
import app.tandemforactual.ui.core.BIOMETRIC_LOCK_ENABLED_KEY
import app.tandemforactual.ui.core.WATCH_SHOWN_BUDGET
import app.tandemforactual.ui.core.automation.AutomationTarget
import app.tandemforactual.watch.WatchState
import app.tandemforactual.watch.WatchSummary

/**
 * Sends the watch what it should show while Tandem isn't open, through [publish]. With app lock set to update the watch
 * only after an unlock, only a refresh right after an unlocked session ([afterUnlock]) sends numbers, and an encrypted
 * budget then shows Locked; a watch whose budget is no longer open here is cleared at once. Otherwise an encrypted budget that can't be read in the background leaves the watch on the
 * numbers it last got for that budget.
 */
suspend fun refreshWatch(
    database: TandemDatabase,
    afterUnlock: Boolean,
    todayIso: String,
    nowEpochMs: Long,
    openBudget: suspend (AutomationTarget) -> TandemDatabase,
    publish: suspend (WatchSummary?) -> Unit,
) {
    val preferences = AppPreferencesStore(database).read()
    val waitsForUnlock =
        preferences[BIOMETRIC_LOCK_ENABLED_KEY]?.toBooleanStrictOrNull() == true && WatchSettings.from(preferences).summaryAfterUnlock
    if (!afterUnlock && waitsForUnlock && sharedBudgetId(preferences) != null) return
    val summary = watchSummary(database, preferences, todayIso, nowEpochMs, openBudget)
    val keepsShown =
        summary?.state == WatchState.LOCKED &&
            !waitsForUnlock &&
            preferences[WATCH_SHOWN_BUDGET] == sharedBudgetId(preferences)
    if (!keepsShown) publishToWatch(database, summary, publish)
}

/** Sends [summary] through [publish] and remembers whether the watch now shows the open budget's numbers. */
suspend fun publishToWatch(
    database: TandemDatabase,
    summary: WatchSummary?,
    publish: suspend (WatchSummary?) -> Unit,
) {
    publish(summary)
    val store = AppPreferencesStore(database)
    val shown = summary?.takeIf { it.state != WatchState.LOCKED }?.let { sharedBudgetId(store.read()) }
    store.putValue(WATCH_SHOWN_BUDGET, shown.orEmpty())
}
