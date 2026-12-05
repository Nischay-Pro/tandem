package app.tandemforactual.data.store

private const val REFUSED_KEY = "internal:read-only-refused"
private const val HELD_KEY = "internal:read-only-held"
private const val POSTED_KEY = "internal:read-only-posted"

/** What the one read-only notification says: changes refused outside the app, and changes waiting on this device. */
data class ReadOnlyNoticeCounts(
    val refused: Int,
    val held: Int,
)

private fun Map<String, String>.readOnlyCounts(held: Int?) =
    ReadOnlyNoticeCounts(this[REFUSED_KEY]?.toIntOrNull() ?: 0, held ?: this[HELD_KEY]?.toIntOrNull() ?: 0)

/** Counts one change refused outside the app, and returns what the notification should now say. */
suspend fun AppPreferencesStore.recordReadOnlyRefusal(): ReadOnlyNoticeCounts {
    val saved = read().readOnlyCounts(null)
    val counts = saved.copy(refused = saved.refused + 1)
    putValue(REFUSED_KEY, counts.refused.toString())
    putValue(POSTED_KEY, counts.toString())
    return counts
}

/**
 * What a background run should say while read-only, given the [held] writes waiting on this device, or null when it has
 * nothing new to say since the last notification.
 */
suspend fun AppPreferencesStore.readOnlyNoticeAfterSync(held: Int): ReadOnlyNoticeCounts? {
    val saved = read()
    val counts = saved.readOnlyCounts(held)
    putValue(HELD_KEY, held.toString())
    if ((counts.refused == 0 && held == 0) || saved[POSTED_KEY] == counts.toString()) return null
    putValue(POSTED_KEY, counts.toString())
    return counts
}

/** Starts counting again, once read-only is off. */
suspend fun AppPreferencesStore.clearReadOnlyNotices() {
    listOf(REFUSED_KEY, HELD_KEY, POSTED_KEY).forEach { remove(it) }
}

/** Writes waiting on this device to reach Actual: what read-only holds back. */
suspend fun LocalBudgetRepository.heldWriteCount(budgetId: String): Int =
    budgetWrites(budgetId).count { it.status == LocalWriteStatus.QUEUED.name.lowercase() }
