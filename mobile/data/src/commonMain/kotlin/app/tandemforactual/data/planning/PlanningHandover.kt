package app.tandemforactual.data.planning

import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.store.AppPreferencesStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.withLock
import kotlinx.io.IOException

private const val COPY_BATCH = 100

/** Each replaced copy and the one that took its place; guarded by [planningLock]. */
private val replacements = mutableMapOf<PlanningRecordDao, PlanningRecordDao>()

internal fun PlanningRecordDao.replacement(): PlanningRecordDao? = replacements[this]

internal fun PlanningRecordDao.requireNotReplaced() {
    if (this in replacements) throw IOException("This copy of the budget was replaced")
}

suspend fun TandemDatabase.hasPlanning(budgetId: String): Boolean = planningRecordDao().hasMessages(budgetId)

/** [hasPlanning], again after every write. */
fun TandemDatabase.planningPresence(budgetId: String): Flow<Boolean> = planningRecordDao().observeHasMessages(budgetId)

/**
 * Copies [budgetId]'s planning records into [to] as they are, sealed and still waiting or not, with the preferences named
 * after [preferencesPrefix], then runs [replace], with no planning write in between; the caller keeps extension sync out.
 * Once [replace] returns, this database is the replaced copy, and a write still meant for it, such as one that waited, is
 * made in [to] instead. [to] must stay open long enough for those.
 *
 * No transaction spans the two: on a driver with its own connection pool, as SQLCipher's on Android, a transaction
 * belongs to a thread, and suspending into the other database can resume on another one, which then waits for ever.
 */
suspend fun TandemDatabase.handOverPlanning(
    budgetId: String,
    to: TandemDatabase,
    preferencesPrefix: String,
    replace: suspend () -> Unit,
) = planningLock.withLock {
    val from = planningRecordDao()
    val into = to.planningRecordDao()
    inBatches({ from.recordsPage(budgetId, COPY_BATCH, it) }, into::upsertAll)
    inBatches({ from.messagesPage(budgetId, COPY_BATCH, it) }, into::insertMessages)
    inBatches({ from.historyPage(budgetId, COPY_BATCH, it) }, into::insertHistoryPage)
    from.clock(budgetId)?.let { into.saveClock(it) }
    val preferences = AppPreferencesStore(this@handOverPlanning).read().filterKeys { it.startsWith(preferencesPrefix) }
    preferences.forEach { (name, value) -> AppPreferencesStore(to).putValue(name, value) }
    replace()
    replacements[from] = into
}

private suspend fun <T> inBatches(
    page: suspend (offset: Int) -> List<T>,
    save: suspend (List<T>) -> Unit,
) {
    var offset = 0
    do {
        val rows = page(offset)
        save(rows)
        offset += rows.size
    } while (rows.size == COPY_BATCH)
}
