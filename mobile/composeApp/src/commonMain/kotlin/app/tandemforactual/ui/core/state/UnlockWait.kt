package app.tandemforactual.ui.core.state

private const val UNLOCK_ATTEMPTS_BEFORE_WAIT = 5
private val UNLOCK_WAIT_STEPS_MILLIS = listOf(30_000L, 120_000L, 600_000L, 1_800_000L)

/** How long to wait after this many wrong passwords in a row, or 0 when the next try needs no wait. */
internal fun unlockWaitMillis(failures: Int): Long {
    if (failures <= 0 || failures % UNLOCK_ATTEMPTS_BEFORE_WAIT != 0) return 0L
    val step = failures / UNLOCK_ATTEMPTS_BEFORE_WAIT - 1
    return UNLOCK_WAIT_STEPS_MILLIS[step.coerceAtMost(UNLOCK_WAIT_STEPS_MILLIS.lastIndex)]
}

/**
 * The wait after wrong passwords: its length, and when it started in milliseconds since the device did. The phone's date
 * and time play no part in it.
 */
internal data class UnlockWait(
    val millis: Long = 0L,
    val startedAt: Long = 0L,
) {
    /** What's left of the wait at [elapsed]. All of it when the device restarted since, as its clock then starts anew. */
    fun left(elapsed: Long): Long = if (elapsed < startedAt) millis else (millis - (elapsed - startedAt)).coerceAtLeast(0L)

    /** This wait, started again from [elapsed] when the device restarted since. */
    fun afterRestart(elapsed: Long): UnlockWait = if (elapsed < startedAt) copy(startedAt = elapsed) else this

    fun encode(): String = "$millis:$startedAt"

    companion object {
        const val PREFERENCE = "unlockWait"

        /** When an earlier version's wait ended, by the phone's date and time. */
        const val EARLIER_PREFERENCE = "unlockRetryAtEpochMillis"

        fun decode(saved: String): UnlockWait? {
            val parts = saved.split(":").mapNotNull { it.toLongOrNull()?.coerceAtLeast(0L) }
            return if (parts.size == 2) UnlockWait(parts[0], parts[1]) else null
        }

        /** What was left of an earlier version's wait, and never more than the whole of it. */
        fun fromEarlier(
            retryAtEpochMillis: Long,
            failures: Int,
            nowEpochMillis: Long,
            elapsed: Long,
        ): UnlockWait = UnlockWait((retryAtEpochMillis - nowEpochMillis).coerceIn(0L, unlockWaitMillis(failures)), elapsed)
    }
}

/** The wait [saved] holds, taking over one an earlier version started, or null when there's none. */
internal fun restoredUnlockWait(
    saved: Map<String, String>,
    failures: Int,
    nowEpochMillis: () -> Long,
    elapsed: () -> Long,
): UnlockWait? {
    saved[UnlockWait.PREFERENCE]?.let { return UnlockWait.decode(it) }
    val earlier = saved[UnlockWait.EARLIER_PREFERENCE]?.toLongOrNull()?.takeIf { it > 0L }
    return earlier?.let { UnlockWait.fromEarlier(it, failures, nowEpochMillis(), elapsed()) }
}
