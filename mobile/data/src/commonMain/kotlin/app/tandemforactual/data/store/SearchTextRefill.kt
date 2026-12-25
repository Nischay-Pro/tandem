package app.tandemforactual.data.store

import androidx.room3.withWriteTransaction
import app.tandemforactual.data.database.SEARCH_TEXT_VERSION
import app.tandemforactual.data.database.foldedNotes
import app.tandemforactual.data.database.tagColumn
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.yield

internal const val SEARCH_TEXT_VERSION_KEY = "internal:search-text-version"
internal const val SEARCH_TEXT_BATCH = 500

/** Lets one pass at a time fill the search columns of a database, so a search and the background start share the work. */
internal class SearchTextFill {
    val lock = Mutex()
}

/**
 * Writes the folded notes and tags of every transaction when the fold stored with the rows isn't the current one, in short
 * batches that each take the database's write lock only for their own rows and never the sync's, and says how many rows it
 * has read. Callers at once take turns, so the second finds the work done. Every writer of a row's notes derives the columns
 * (see withNotes), so a row written behind the pass is already right and one pass is enough before the version is stored.
 * A pass that is stopped stores nothing, so the next one runs again and writes only the rows still to be filled. Only the
 * two search columns change, so edits still waiting are untouched.
 */
suspend fun LocalBudgetRepository.ensureSearchTextCurrent(
    batchSize: Int = SEARCH_TEXT_BATCH,
    onProgress: (Int) -> Unit = {},
) {
    val preferences = AppPreferencesStore(database)
    if (isSearchTextCurrent(preferences)) return
    searchTextFill.lock.withLock {
        if (isSearchTextCurrent(preferences)) return
        var done = 0
        fillSearchText(batchSize) { rows ->
            done += rows
            onProgress(done)
        }
        preferences.putValue(SEARCH_TEXT_VERSION_KEY, SEARCH_TEXT_VERSION.toString())
    }
}

private suspend fun isSearchTextCurrent(preferences: AppPreferencesStore): Boolean =
    preferences.read()[SEARCH_TEXT_VERSION_KEY] == SEARCH_TEXT_VERSION.toString()

private suspend fun LocalBudgetRepository.fillSearchText(
    batchSize: Int,
    onRead: (Int) -> Unit,
) {
    val dao = database.budgetRecordDao()
    var budgetId = dao.findNextBudgetId("")
    while (budgetId != null) {
        var recordId = ""
        while (true) {
            currentCoroutineContext().ensureActive()
            val batch = dao.findSearchTextBatch(budgetId, recordId, batchSize)
            if (batch.isEmpty()) break
            val stale = batch.filter { it.searchText != foldedNotes(it.notes) || it.searchTags != tagColumn(it.notes) }
            if (stale.isNotEmpty()) {
                database.withWriteTransaction {
                    stale.forEach { row ->
                        dao.updateSearchText(row.budgetId, row.recordId, row.notes, foldedNotes(row.notes), tagColumn(row.notes))
                    }
                }
            }
            recordId = batch.last().recordId
            onRead(batch.size)
            yield()
        }
        budgetId = dao.findNextBudgetId(budgetId)
    }
}
