package app.tandemforactual.data.store

import kotlinx.serialization.json.add

/** What the paired watch may show: nothing, only the budget's name, names without amounts, or everything. */
enum class WatchState(
    val code: String,
) {
    NONE("none"),
    LOCKED("locked"),
    HIDDEN("hidden"),
    READY("ready"),
}

/**
 * The watch's state for the open budget. [opened] is true only while Tandem is on screen with the budget unlocked;
 * an encrypted budget can't be read any other time, and app lock waits for it unless the person allowed otherwise.
 */
fun watchState(
    preferences: Map<String, String>,
    opened: Boolean,
): WatchState {
    if ((sharedBudgetId(preferences) == null)) return WatchState.NONE
    val encrypted = preferences["selectedBudgetEncrypted"] == "true"
    return when {
        !opened && (encrypted || watchWaitsForUnlock(preferences)) -> WatchState.LOCKED
        preferences["privacyModeEnabled"] == "true" -> WatchState.HIDDEN
        else -> WatchState.READY
    }
}

/** Whether app lock keeps the watch locked until Tandem is unlocked, so a locked summary must replace shown numbers. */
fun watchWaitsForUnlock(preferences: Map<String, String>): Boolean =
    preferences["biometricLockEnabled"] == "true" && WatchSettings.from(preferences).summaryAfterUnlock

/** Whether the watch can add a transaction right now; it's offered only when the phone would take it. */
fun watchQuickAddOpen(
    preferences: Map<String, String>,
    state: WatchState,
): Boolean = state != WatchState.NONE && watchQuickAddRefusal(preferences) == null

/** Why the phone won't take a watch entry. */
enum class WatchQuickAddRefusal {
    QUICK_ADD_OFF,
    NO_BUDGET,
    READ_ONLY,
}

/** Why the phone won't take a watch entry right now, or null when it will. */
fun watchQuickAddRefusal(preferences: Map<String, String>): WatchQuickAddRefusal? =
    when {
        !WatchSettings.from(preferences).quickAddEnabled -> WatchQuickAddRefusal.QUICK_ADD_OFF
        (sharedBudgetId(preferences) == null) -> WatchQuickAddRefusal.NO_BUDGET
        readOnlyReason(preferences) != null -> WatchQuickAddRefusal.READ_ONLY
        else -> null
    }

/** The same length for every name, so a masked list doesn't hint at which name is which. */
const val MASKED_NAME = "•••••"
