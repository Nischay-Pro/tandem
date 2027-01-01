package app.tandemforactual.api.client

import androidx.sqlite.SQLiteException
import app.tandemforactual.data.actual.ActualDatabase
import app.tandemforactual.data.database.ActualBudgetFiles
import app.tandemforactual.data.database.MAX_SET_ASIDE_COPIES
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** The copy is damaged and stays where it is, as no more can be set aside. Only "Download again" replaces it. */
const val DEVICE_COPY_UNREADABLE_ERROR = "device_copy_unreadable"

/** The database open on the device's copy, and the Actual file it holds. */
internal class StoredCopy(
    val db: ActualDatabase,
    val fileId: String,
)

/**
 * The copy [open] opens, or null once there's none to use: a half made one is deleted and a damaged one set aside. Any
 * other failure to read it is thrown with the copy untouched.
 */
internal fun TandemApiClient.storedCopy(
    files: ActualBudgetFiles,
    budgetId: String,
    open: () -> ActualDatabase?,
): StoredCopy? {
    var db: ActualDatabase? = null
    var copy: StoredCopy? = null
    try {
        val opened = open() ?: return null
        db = opened
        copy = opened.savedFileId()?.let { StoredCopy(opened, it) }
        if (copy == null) {
            opened.close()
            files.spoiled.discard(budgetId)
        }
    } catch (error: SQLiteException) {
        db?.close()
        if (!error.meansDamaged()) throw error
        setAsideUnreadable(files, budgetId, error)
    }
    return copy
}

/** The file id is written last, so a download that never finished has none. */
private fun ActualDatabase.savedFileId(): String? {
    val table = first("SELECT 1 AS found FROM sqlite_master WHERE type = 'table' AND name = 'tandem_direct_sync'")
    return table?.let { first("SELECT file_id FROM tandem_direct_sync WHERE id = 1")?.get("file_id") as String? }
}

/** SQLite's own words for a damaged file, which every driver passes on; anything else may work next time. */
private fun SQLiteException.meansDamaged(): Boolean = DAMAGE.any { message.orEmpty().contains(it) }

/**
 * Sets the damaged copy aside, keeping the ones set aside before. With [MAX_SET_ASIDE_COPIES] kept already, this fails
 * with [DEVICE_COPY_UNREADABLE_ERROR] and everything stays, so nothing is deleted and the storage can't fill up.
 */
internal fun TandemApiClient.setAsideUnreadable(
    files: ActualBudgetFiles,
    budgetId: String,
    failure: Exception,
) {
    if (!moveAside(files, budgetId)) throw TandemApiException(DEVICE_COPY_UNREADABLE_ERROR, cause = failure)
}

/** Whether there was room to set [budgetId]'s copy aside beside the earlier ones. */
private fun TandemApiClient.moveAside(
    files: ActualBudgetFiles,
    budgetId: String,
): Boolean {
    val room = files.setAsideCopies(budgetId).size < MAX_SET_ASIDE_COPIES
    if (room) {
        files.spoiled.setAside(budgetId, "reset-${now()}")
        setAsideNotices.value = files.spoiled.notices
    }
    return room
}

/**
 * [retireBudget] for a copy that can't open again: the earlier set aside copies stay, and once there's no room the copy
 * stays too.
 */
suspend fun TandemApiClient.retireUnusableBudget(budgetId: String) = closingBudget(budgetId) { files -> moveAside(files, budgetId) }

suspend fun TandemApiClient.loadUnreadableCopyNotices() {
    withContext(Dispatchers.IO) { budgetMutex.withLock { setAsideNotices.value = budgetFiles?.spoiled?.notices.orEmpty() } }
}

suspend fun TandemApiClient.forgetUnreadableCopyNotice(budgetId: String) {
    withContext(Dispatchers.IO) { budgetFiles?.spoiled?.forgetNotice(budgetId) }
    loadUnreadableCopyNotices()
}

private val DAMAGE = listOf("database disk image is malformed", "malformed database schema", "file is not a database")
