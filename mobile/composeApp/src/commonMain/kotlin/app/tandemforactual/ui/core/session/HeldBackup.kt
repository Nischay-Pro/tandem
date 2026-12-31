package app.tandemforactual.ui.core.session

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.tandemforactual.data.planning.BackupArchive
import app.tandemforactual.ui.core.platform.elapsedMillisSinceBoot

/** How many of a restore's Tandem extras are saved; [total] is 0 while the budget itself is restored. */
internal data class RestoreProgress(
    val saved: Int,
    val total: Int,
)

/** How long a picked backup stays while the app is locked before it is deleted. */
internal const val HELD_BACKUP_LOCKED_LIMIT_MILLIS = 10L * 60 * 1000

/**
 * The picked backup file and its passphrase, held only while the user can still restore from it. It belongs to the
 * session, so the app lock, which takes the screen away, doesn't lose it; only leaving for real, or a long lock, deletes it.
 */
internal class HeldBackup(
    private val monotonicMillis: () -> Long = ::elapsedMillisSinceBoot,
) {
    var path by mutableStateOf<String?>(null)
    var passphrase: String? = null

    /** The restore in progress, which outlives the page it was started on. */
    var restoring by mutableStateOf<RestoreProgress?>(null)
    private var lockedAt = -1L

    fun forget() {
        BackupArchive.discard(path)
        path = null
        passphrase = null
        lockedAt = -1L
    }

    /** Starts the clock on a lock, or deletes the file when [locked] ended after more than the limit. */
    fun lockChanged(locked: Boolean) {
        if (path == null) return
        if (locked) {
            passphrase = null
            if (lockedAt < 0) lockedAt = monotonicMillis()
        } else {
            expireIfStale()
            lockedAt = -1L
        }
    }

    /** The time left before a locked file goes, or null when it isn't locked. */
    fun remainingLockedMillis(): Long? =
        if (lockedAt < 0) null else maxOf(HELD_BACKUP_LOCKED_LIMIT_MILLIS - (monotonicMillis() - lockedAt), 0L)

    /** Deletes the file when it has been locked away for longer than the limit; true when it did. */
    fun expireIfStale(): Boolean {
        val stale = remainingLockedMillis() == 0L
        if (stale) forget()
        return stale
    }
}
