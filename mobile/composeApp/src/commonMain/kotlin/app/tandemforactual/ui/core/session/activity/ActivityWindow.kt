package app.tandemforactual.ui.core.session.activity

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.findRecord
import app.tandemforactual.ui.core.ACTIVITY_TRANSACTION_PAGE_SIZE
import app.tandemforactual.ui.core.ACTIVITY_WINDOW_MAX_ROWS
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.SessionHost
import app.tandemforactual.ui.core.session.recoverExpected
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_activity_older_failed
import app.tandemforactual.ui.generated.resources.session_activity_refresh_failed
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.StringResource

private const val RECORD_TYPE = "transaction"

/**
 * The transactions Activity shows: a window of the list read from the database, in either direction, that drops the
 * rows far from the view as more load. One window serves every screen that shows the list.
 */
internal class ActivityWindow(
    private val host: SessionHost,
) {
    /** A list once read never changes, so a reader keeps a whole one while the next is read. */
    var rows by mutableStateOf(emptyList<BudgetRecordEntity>())
        private set

    var version by mutableStateOf(0)
        private set

    var budgetId by mutableStateOf("")
        private set

    var request by mutableStateOf<ActivityWindowRequest?>(null)
        private set

    var hasOlder by mutableStateOf(false)
        private set

    var hasNewer by mutableStateOf(false)
        private set

    var isLoading by mutableStateOf(false)
        private set

    var error by mutableStateOf<UiText?>(null)
        private set

    /** The date of the row just above the first one held, so the first row's day header doesn't change as the window slides. */
    var aboveDate by mutableStateOf<String?>(null)
        private set

    /** Counts the times the rows held changed, whether by scrolling or by an edit to the budget. */
    var changes by mutableStateOf(0)
        private set

    /** Changes when a different list opens, so a selection made in the old one is dropped. */
    var generation by mutableStateOf(0)
        private set

    private var source: ActivityWindowSource? = null
    private var failed = Failed.OLDER
    private val mutex = Mutex()

    /** Opens the list for [budgetId] at [start], replacing what the window held. */
    suspend fun open(
        budgetId: String,
        request: ActivityWindowRequest,
        start: WindowStart = WindowStart.Top,
    ) {
        work(budgetId, Res.string.session_activity_older_failed) { repository ->
            val started = generation
            val opened = ActivityWindowSource.open(repository, budgetId, request)
            val found = opened.read(repository.findStart(budgetId, start), start)
            val listed = found.rows.map { it.row }
            publish(started) {
                source = opened
                changes += 1
                this.budgetId = budgetId
                this.request = request
                rows = listed
                hasOlder = found.hasOlder
                hasNewer = found.above != null
                aboveDate = found.above?.row?.recordDate
                error = null
                version += 1
                generation += 1
            }
        }
    }

    /** Adds the rows after the last one, dropping rows from the top when the window is full. */
    suspend fun loadOlder(budgetId: String) {
        if (!hasOlder || budgetId != this.budgetId) return
        failed = Failed.OLDER
        work(budgetId, Res.string.session_activity_older_failed) {
            val started = generation
            val reading = source ?: return@work
            val last = rows.lastOrNull()?.let(reading::entry)
            val known = rows.mapTo(mutableSetOf(), BudgetRecordEntity::recordId)
            val read = reading.after(last, ACTIVITY_TRANSACTION_PAGE_SIZE + 1)
            val page = read.take(ACTIVITY_TRANSACTION_PAGE_SIZE)
            val added = page.map { it.row }.filter { it.recordId !in known }
            publish(started) {
                changes += 1
                rows = rows + added
                val extra = rows.size - ACTIVITY_WINDOW_MAX_ROWS
                if (extra > 0) {
                    aboveDate = rows[extra - 1].recordDate
                    rows = rows.drop(extra)
                    hasNewer = true
                }
                hasOlder = read.size > ACTIVITY_TRANSACTION_PAGE_SIZE
                version += 1
            }
        }
    }

    /** Adds the rows before the first one, dropping rows from the bottom when the window is full. */
    suspend fun loadNewer(budgetId: String) {
        if (!hasNewer || budgetId != this.budgetId) return
        failed = Failed.NEWER
        work(budgetId, Res.string.session_activity_older_failed) {
            val started = generation
            val reading = source ?: return@work
            val first = rows.firstOrNull()?.let(reading::entry) ?: return@work
            val known = rows.mapTo(mutableSetOf(), BudgetRecordEntity::recordId)
            val read = reading.before(first, ACTIVITY_TRANSACTION_PAGE_SIZE + 1)
            val page = read.takeLast(ACTIVITY_TRANSACTION_PAGE_SIZE)
            val added = page.map { it.row }.filter { it.recordId !in known }
            publish(started) {
                changes += 1
                rows = added + rows
                aboveDate = read.getOrNull(read.size - ACTIVITY_TRANSACTION_PAGE_SIZE - 1)?.row?.recordDate
                val extra = rows.size - ACTIVITY_WINDOW_MAX_ROWS
                if (extra > 0) {
                    rows = rows.dropLast(extra)
                    hasOlder = true
                }
                hasNewer = read.size > ACTIVITY_TRANSACTION_PAGE_SIZE
                version += 1
            }
        }
    }

    /**
     * Reads the rows the window holds again, by their place in the list, after a change to the budget: a row that changed
     * is replaced where it is, one added or removed inside the window appears or goes, and the rest stay as they are. A
     * window at the top of the list stays there, so a row added above its first one shows too.
     */
    suspend fun refresh(budgetId: String) {
        if (budgetId != this.budgetId || request == null) return
        failed = Failed.REFRESH
        work(budgetId, Res.string.session_activity_refresh_failed) { repository ->
            val started = generation
            val current = request ?: return@work
            val held = rows
            val reading = ActivityWindowSource.open(repository, budgetId, current)
            val above = held.firstOrNull()?.takeIf { hasNewer }?.let { reading.before(reading.entry(it), 1).firstOrNull() }
            val size = maxOf(held.size, ACTIVITY_TRANSACTION_PAGE_SIZE)
            val read = reading.after(above, size + 1)
            val found = read.take(size).map { it.row }
            val changed = found != held
            publish(started) {
                source = reading
                changes += 1
                if (changed) {
                    rows = found
                    version += 1
                }
                hasNewer = above != null
                aboveDate = above?.row?.recordDate
                hasOlder = read.size > size
            }
        }
    }

    /** Tries again what last failed. */
    suspend fun retry(budgetId: String) {
        error = null
        when (failed) {
            Failed.OLDER -> loadOlder(budgetId)
            Failed.NEWER -> loadNewer(budgetId)
            Failed.REFRESH -> refresh(budgetId)
        }
    }

    /** Forgets the window, for sign-out or switching budgets. */
    fun reset() {
        source = null
        Snapshot.withMutableSnapshot {
            rows = emptyList()
            budgetId = ""
            aboveDate = null
            request = null
            changes += 1
            hasOlder = false
            hasNewer = false
            error = null
            version += 1
            generation += 1
        }
    }

    /** Writes what was read on the main thread, all at once, unless the window switched lists since [started]. */
    private suspend fun publish(
        started: Int,
        write: () -> Unit,
    ) = withContext(Dispatchers.Main.immediate) {
        if (generation == started) Snapshot.withMutableSnapshot(write)
    }

    private suspend fun work(
        budgetId: String,
        failure: StringResource,
        block: suspend (LocalBudgetRepository) -> Unit,
    ) {
        val repository = host.repository ?: return
        if (budgetId.isBlank()) return
        if (!host.isCurrentIdentityCacheOwner()) {
            host.clearCachedBudgetPresentation()
            return
        }
        mutex.withLock {
            isLoading = true
            error = null
            try {
                recoverExpected({ block(repository) }) { if (host.repository === repository) error = uiText(failure) }
            } finally {
                isLoading = false
            }
        }
    }

    private suspend fun LocalBudgetRepository.findStart(
        budgetId: String,
        start: WindowStart,
    ): BudgetRecordEntity? {
        val record = (start as? WindowStart.AtRecord)?.let { findRecord(budgetId, RECORD_TYPE, it.recordId) }
        return record?.takeUnless { it.isParent || it.localDeleted }
    }

    private suspend fun ActivityWindowSource.read(
        anchor: BudgetRecordEntity?,
        start: WindowStart,
    ): Opened {
        val page = ACTIVITY_TRANSACTION_PAGE_SIZE
        val half = page / 2
        val listed: List<WindowEntry>
        val more: Boolean
        if (anchor != null) {
            val entry = entry(anchor)
            val below = after(entry, half + 1)
            listed = before(entry, half) + entry + below.take(half)
            more = below.size > half
        } else {
            val read = (start as? WindowStart.AtDate)?.let { atDate(it.dateIso, page + 1) } ?: after(null, page + 1)
            listed = read.take(page)
            more = read.size > page
        }
        return Opened(listed, more, listed.firstOrNull()?.let { before(it, 1).firstOrNull() })
    }

    private class Opened(
        val rows: List<WindowEntry>,
        val hasOlder: Boolean,
        val above: WindowEntry?,
    )
}

private enum class Failed { OLDER, NEWER, REFRESH }
