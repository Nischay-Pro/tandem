package app.tandemforactual.data.store

import kotlin.uuid.Uuid

private const val BUDGET_TAG_PREFIX = "internal:watch-budget-tag:"
private const val ADDED_ENTRIES_KEY = "internal:watch-added-entries-v1"
private const val TAG_LENGTH = 16
private const val ADDED_ENTRIES_KEPT = 200
private const val ATTEMPT_MARK = "?"

/**
 * The opaque tag each budget on this device gives the watch, made at random the first time it is asked for and kept
 * with the device's other local data, so the same budget keeps it across restarts and re-linking and erasing drops it.
 */
suspend fun AppPreferencesStore.watchBudgetTag(budgetId: String): String {
    val name = BUDGET_TAG_PREFIX + budgetId
    update(name) { it ?: Uuid.random().toHexString().take(TAG_LENGTH) }
    return checkNotNull(read()[name])
}

/** Remembers, before the add starts, that the watch entry [entryId] may be added: a crash in between leaves the mark. */
suspend fun AppPreferencesStore.markWatchEntryAttempted(entryId: String) = remember(attempted(entryId), entryId)

/** Remembers that the watch entry [entryId] was added to some budget, whichever one is open when it is sent again. */
suspend fun AppPreferencesStore.rememberWatchEntryAdded(entryId: String) = remember(entryId, entryId)

/** Takes the mark of [markWatchEntryAttempted] back after an add that did not happen. */
suspend fun AppPreferencesStore.clearWatchEntryAttempt(entryId: String) = remember(null, entryId)

private suspend fun AppPreferencesStore.remember(
    line: String?,
    entryId: String,
) {
    update(ADDED_ENTRIES_KEY) { saved ->
        ((saved?.lines().orEmpty().filterNot { it == entryId || it == attempted(entryId) }) + listOfNotNull(line))
            .takeLast(ADDED_ENTRIES_KEPT)
            .joinToString("\n")
    }
}

private fun attempted(entryId: String) = "$ATTEMPT_MARK$entryId"

/** Whether the watch entry [entryId] was added here earlier, which survives restarts. */
suspend fun AppPreferencesStore.watchEntryWasAdded(entryId: String): Boolean = entryId in read()[ADDED_ENTRIES_KEY]?.lines().orEmpty()

/** Whether an add of the watch entry [entryId] was started and may or may not have finished, such as before a crash. */
suspend fun AppPreferencesStore.watchEntryMayHaveBeenAdded(entryId: String): Boolean =
    attempted(entryId) in read()[ADDED_ENTRIES_KEY]?.lines().orEmpty()
