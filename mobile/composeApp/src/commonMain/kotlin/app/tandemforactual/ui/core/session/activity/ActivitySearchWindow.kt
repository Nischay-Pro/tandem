package app.tandemforactual.ui.core.session.activity

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.data.store.ActivityScanOrder
import app.tandemforactual.data.store.ActivitySearchFacts
import app.tandemforactual.data.store.ActivitySearchSpec
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.countActivitySearch
import app.tandemforactual.data.store.readSearchFacts
import app.tandemforactual.data.store.searchActivityRows
import app.tandemforactual.ui.core.ACTIVITY_REFRESH_MARGIN
import app.tandemforactual.ui.core.ACTIVITY_SEARCH_ID_BATCH
import app.tandemforactual.ui.core.ACTIVITY_SEARCH_RECOUNT_QUIET_MS
import app.tandemforactual.ui.core.ACTIVITY_TRANSACTION_PAGE_SIZE
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.SessionHost
import app.tandemforactual.ui.core.session.recoverExpected
import app.tandemforactual.ui.core.state.TransactionItem
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_activity_older_failed
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The transactions a search finds, read from the database a page at a time while the search runs in steps, so a rare
 * word on a big budget shows its first matches as they are found. A new search, or closing the budget, cancels the old.
 */
internal class ActivitySearchWindow(
    private val host: SessionHost,
    private val preparation: ActivitySearchPreparation,
) {
    /** The matches read so far. A list once read never changes; what is read here is published on the main thread. */
    var rows by mutableStateOf(emptyList<BudgetRecordEntity>())
        private set

    /** How many rows match, known once the search has been through the whole list. */
    var matchCount by mutableStateOf<Long?>(null)
        private set

    var isSearching by mutableStateOf(false)
        private set

    var hasMore by mutableStateOf(false)
        private set

    var error by mutableStateOf<UiText?>(null)
        private set

    /** Counts the times [rows] changed, so what is built from them is built again. */
    var version by mutableStateOf(0)
        private set

    /** The search the [rows] answer. */
    var answered by mutableStateOf<ActivitySearchSpec?>(null)
        private set

    /** The rows as the list shows them, built by the shell from [rows]. */
    var items by mutableStateOf<List<TransactionItem>>(emptyList())

    /** True once the search has read to its first page or to the end, so an empty list then really means no match. */
    var hasFirstPage by mutableStateOf(false)
        private set

    private var job: Job? = null
    private var countJob: Job? = null
    private var next: BudgetRecordEntity? = null
    private var scanOrder: ActivityScanOrder? = null
    private var searched: Searched? = null

    private data class Searched(
        val budgetId: String,
        val spec: ActivitySearchSpec,
        val order: ActivitySearchOrder,
    )

    /**
     * Starts [spec] over [budgetId] in [order]. The rows held stay until the first page of the new
     * search arrives, so typing doesn't empty the list, and a search still running is stopped.
     */
    fun search(
        budgetId: String,
        spec: ActivitySearchSpec,
        order: ActivitySearchOrder,
    ) {
        val wanted = Searched(budgetId, spec, order)
        if (searched == wanted && (isSearching || error == null)) return
        job?.cancel()
        countJob?.cancel()
        searched = wanted
        val repository = host.repository ?: return
        job =
            host.sessionScope.launch(Dispatchers.Main.immediate) {
                isSearching = true
                hasFirstPage = false
                error = null
                recoverExpected({
                    val (scan, first) =
                        withContext(Dispatchers.Default) {
                            preparation.await()
                            val scan = order.build(repository, budgetId)
                            scan to repository.searchActivityRows(budgetId, spec, scan, ACTIVITY_TRANSACTION_PAGE_SIZE)
                        }
                    Snapshot.withMutableSnapshot {
                        rows = first.rows
                        scanOrder = scan
                        next = first.next
                        hasMore = first.next != null
                        hasFirstPage = true
                        answered = spec
                        matchCount = null
                        version += 1
                    }
                    matchCount = withContext(Dispatchers.Default) { repository.countActivitySearch(budgetId, spec) }
                }) { if (host.repository === repository) error = uiText(Res.string.session_activity_older_failed) }
                isSearching = false
            }
    }

    /** Starts the search that last failed again. */
    fun retry() {
        searched?.let { search(it.budgetId, it.spec, it.order) }
    }

    /** Adds the next page of matches. */
    fun loadMore(budgetId: String) {
        val current = searched?.takeIf { it.budgetId == budgetId } ?: return
        val after = next ?: return
        val scan = scanOrder ?: return
        val repository = host.repository ?: return
        if (isSearching) return
        job =
            host.sessionScope.launch(Dispatchers.Main.immediate) {
                isSearching = true
                recoverExpected({
                    val page =
                        withContext(Dispatchers.Default) {
                            repository.searchActivityRows(budgetId, current.spec, scan, ACTIVITY_TRANSACTION_PAGE_SIZE, after)
                        }
                    Snapshot.withMutableSnapshot {
                        rows = rows + page.rows
                        next = page.next
                        hasMore = page.next != null
                        version += 1
                    }
                }) { if (host.repository === repository) error = uiText(Res.string.session_activity_older_failed) }
                isSearching = false
            }
    }

    /** The last list position on screen, so a refresh reads that far and no further. */
    var visibleEnd = 0

    /**
     * Reads the first page and what is on screen again after a change to the budget, keeping the rows below as they are
     * while the row the read ends at is still where it was. The count is marked as being counted and read again once quiet.
     */
    suspend fun refresh(budgetId: String) {
        val current = searched?.takeIf { it.budgetId == budgetId && hasFirstPage } ?: return
        val repository = host.repository ?: return
        recoverExpected({
            val held = rows
            val size = minOf(held.size, maxOf(visibleEnd + ACTIVITY_REFRESH_MARGIN, ACTIVITY_TRANSACTION_PAGE_SIZE)).coerceAtLeast(1)
            val scan = current.order.build(repository, budgetId)
            val read = repository.searchActivityRows(budgetId, current.spec, scan, size)
            if (searched != current) return@recoverExpected
            val keepsTail = size < held.size && read.next?.recordId == held[size - 1].recordId
            val updated = if (keepsTail) read.rows + held.drop(size) else read.rows
            val changed = updated != held
            Snapshot.withMutableSnapshot {
                if (changed) {
                    rows = updated
                    version += 1
                }
                scanOrder = scan
                if (!keepsTail) {
                    next = read.next
                    hasMore = read.next != null
                }
            }
        }) { }
        recount(current, repository)
    }

    /** Counts the matches again once changes have been quiet for a while; a later change or search cancels it. */
    private fun recount(
        current: Searched,
        repository: LocalBudgetRepository,
    ) {
        countJob?.cancel()
        matchCount = null
        countJob =
            host.sessionScope.launch(Dispatchers.Main.immediate) {
                recoverExpected({
                    val counted =
                        withContext(Dispatchers.Default) {
                            delay(ACTIVITY_SEARCH_RECOUNT_QUIET_MS)
                            repository.countActivitySearch(current.budgetId, current.spec)
                        }
                    if (searched == current) matchCount = counted
                }) { }
            }
    }

    /** The ids of every match, up to [limit], read a batch at a time, with how many there are in all; null when unreadable. */
    suspend fun matchingIds(
        budgetId: String,
        limit: Int,
    ): SelectAllRows? {
        val current = searched?.takeIf { it.budgetId == budgetId }
        val repository = host.repository
        if (current == null || repository == null) return null
        return recoverExpected({
            val ids = linkedSetOf<String>()
            val scan = current.order.build(repository, budgetId)
            var after: BudgetRecordEntity? = null
            do {
                val page = repository.searchActivityRows(budgetId, current.spec, scan, ACTIVITY_SEARCH_ID_BATCH, after)
                page.rows.mapTo(ids) { it.recordId }
                after = page.next
            } while (after != null && ids.size < limit)
            val total = if (after == null) ids.size.toLong() else repository.countActivitySearch(budgetId, current.spec)
            SelectAllRows(ids.take(limit).toSet(), total)
        }) { null }
    }

    /** What the suggestions and quick filters read of every transaction, from the database; null when unreadable. */
    suspend fun readFacts(
        budgetId: String,
        transferPayees: Set<String>,
        offBudgetAccounts: Set<String>,
        receiptKeys: Set<String>,
    ): ActivitySearchFacts? {
        val repository = host.repository ?: return null
        return recoverExpected({ repository.readSearchFacts(budgetId, transferPayees, offBudgetAccounts, receiptKeys) }) { null }
    }

    /** Forgets the search and stops it. */
    fun cancel() {
        countJob?.cancel()
        countJob = null
        job?.cancel()
        job = null
        searched = null
        answered = null
        next = null
        isSearching = false
        Snapshot.withMutableSnapshot {
            rows = emptyList()
            items = emptyList()
            matchCount = null
            hasMore = false
            hasFirstPage = false
            error = null
            version += 1
        }
    }
}
