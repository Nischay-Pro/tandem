package app.tandemforactual.ui.core.session.activity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import app.tandemforactual.data.database.ActivitySelectionRow
import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.data.store.ActivityWindowOrder
import app.tandemforactual.data.store.countActivityRows
import app.tandemforactual.data.store.findActivitySelection
import app.tandemforactual.data.store.findActivityWindow
import app.tandemforactual.data.store.findTransactionPage
import app.tandemforactual.ui.core.ACTIVITY_SELECT_ALL_LIMIT
import app.tandemforactual.ui.core.ACTIVITY_TRANSACTION_PAGE_SIZE
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.SessionHost
import app.tandemforactual.ui.core.session.activityTransactionRefreshLimit
import app.tandemforactual.ui.core.session.mergeRefreshedActivityTransactions
import app.tandemforactual.ui.core.session.recoverExpected
import app.tandemforactual.ui.core.state.AccountActivitySnapshot
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_activity_older_failed
import app.tandemforactual.ui.generated.resources.session_activity_refresh_failed
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex

private const val CACHED_ACCOUNT_ACTIVITY_LIMIT = 8
private const val ACTIVITY_SELECT_PAGE = 200

/** The rows Select all picked and how many rows the list has. */
internal class SelectAllRows(
    val ids: Set<String>,
    val total: Long,
)

/** Activity transactions loaded a page at a time, and per-account activity kept for quick returns. */
internal class ActivityController(
    private val host: SessionHost,
) {
    /** The list Activity shows, read in windows from the database. */
    val window = ActivityWindow(host)

    /** Prepares what search reads of the notes, in the background. */
    val searchPreparation = ActivitySearchPreparation(host)

    /** The transactions the open search finds. */
    val searchWindow = ActivitySearchWindow(host, searchPreparation)

    /** Replaced, never changed, for the same reason as [ActivityWindow.rows]. */
    var activityTransactionRecords by mutableStateOf(emptyList<BudgetRecordEntity>())
        private set

    var activityTransactionRecordsVersion by mutableStateOf(0)
        private set

    var activityTransactionPageBudgetId by mutableStateOf("")
        private set

    var isLoadingActivityTransactions by mutableStateOf(false)
        private set

    var hasMoreActivityTransactions by mutableStateOf(true)
        private set

    var activityTransactionPageError by mutableStateOf<UiText?>(null)
        private set

    var activityTransactionPageGeneration by mutableStateOf(0)
        private set

    private var activityCursor: BudgetRecordEntity? = null

    private val activityTransactionPageMutex = Mutex()

    suspend fun loadMoreActivityTransactions(
        budgetId: String,
        reset: Boolean = false,
    ) {
        val localRepository = host.repository ?: return
        if (budgetId.isBlank()) return
        if (!host.isCurrentIdentityCacheOwner()) {
            host.clearCachedBudgetPresentation()
            return
        }
        activityTransactionPageMutex.lock()
        try {
            if (reset || activityTransactionPageBudgetId != budgetId) {
                Snapshot.withMutableSnapshot {
                    activityTransactionPageBudgetId = budgetId
                    activityTransactionRecords = emptyList()
                    activityTransactionRecordsVersion += 1
                    activityTransactionPageGeneration += 1
                }
                activityCursor = null
                hasMoreActivityTransactions = true
                activityTransactionPageError = null
            }
            if (!hasMoreActivityTransactions) return
            isLoadingActivityTransactions = true
            activityTransactionPageError = null
            try {
                recoverExpected(
                    {
                        val page =
                            localRepository.findTransactionPage(
                                budgetId = budgetId,
                                cursorDate = activityCursor?.recordDate,
                                cursorId = activityCursor?.recordId.orEmpty(),
                                limit = ACTIVITY_TRANSACTION_PAGE_SIZE,
                                cursorSortOrder = activityCursor?.sortOrder ?: 0.0,
                            )
                        if (activityTransactionPageBudgetId != budgetId) return
                        val knownIds = activityTransactionRecords.asSequence().map(BudgetRecordEntity::recordId).toHashSet()
                        val newRecords = page.filterNot { it.recordId in knownIds }
                        if (newRecords.isNotEmpty()) {
                            Snapshot.withMutableSnapshot {
                                activityTransactionRecords = activityTransactionRecords + newRecords
                                activityTransactionRecordsVersion += 1
                            }
                        }
                        page.lastOrNull()?.let { activityCursor = it }
                        hasMoreActivityTransactions = page.size == ACTIVITY_TRANSACTION_PAGE_SIZE
                    },
                ) { activityTransactionPageError = uiText(Res.string.session_activity_older_failed) }
            } finally {
                isLoadingActivityTransactions = false
            }
        } finally {
            activityTransactionPageMutex.unlock()
        }
    }

    internal suspend fun refreshActivityTransactionPages(budgetId: String) {
        if (activityTransactionPageBudgetId != budgetId) return
        val localRepository = host.repository ?: return
        activityTransactionPageMutex.lock()
        try {
            if (activityTransactionPageBudgetId != budgetId) return
            val refreshLimit = activityTransactionRefreshLimit(activityTransactionRecords.size)
            val previouslyLoaded = activityTransactionRecords
            val previouslyHadMore = hasMoreActivityTransactions
            isLoadingActivityTransactions = true
            try {
                recoverExpected(
                    {
                        val refreshed = localRepository.findTransactionPage(budgetId = budgetId, limit = refreshLimit)
                        if (activityTransactionPageBudgetId != budgetId) return
                        val merged =
                            mergeRefreshedActivityTransactions(
                                previouslyLoaded,
                                refreshed,
                                pageIsComplete =
                                    refreshed.size < refreshLimit,
                            )
                        Snapshot.withMutableSnapshot {
                            activityTransactionRecords = merged
                            activityTransactionRecordsVersion += 1
                        }
                        activityCursor = merged.lastOrNull()
                        hasMoreActivityTransactions = previouslyHadMore || refreshed.size == refreshLimit
                        activityTransactionPageError = null
                    },
                ) { activityTransactionPageError = uiText(Res.string.session_activity_refresh_failed) }
            } finally {
                isLoadingActivityTransactions = false
            }
        } finally {
            activityTransactionPageMutex.unlock()
        }
    }

    /** The ids of the list's rows from the top, a page at a time up to [ACTIVITY_SELECT_ALL_LIMIT], or null if unreadable. */
    suspend fun everyActivityRecordId(budgetId: String): SelectAllRows? {
        val repository = host.repository ?: return null
        return recoverExpected({
            val ids = linkedSetOf<String>()
            var last: BudgetRecordEntity? = null
            while (ids.size < ACTIVITY_SELECT_ALL_LIMIT) {
                val page = repository.findActivityWindow(budgetId, ActivityWindowOrder.NEWEST_FIRST, ACTIVITY_SELECT_PAGE, last)
                page.mapTo(ids, BudgetRecordEntity::recordId)
                last = page.lastOrNull()
                if (page.size < ACTIVITY_SELECT_PAGE) break
            }
            SelectAllRows(ids, repository.countActivityRows(budgetId, null))
        }) { null }
    }

    /** Reads what the bulk actions look at for the selected ids, however many of them the window doesn't hold. */
    fun bulkRecordFetch(budgetId: String): suspend (Set<String>) -> List<ActivitySelectionRow> =
        { ids ->
            val repository = host.repository
            if (repository == null || ids.isEmpty()) emptyList() else repository.findActivitySelection(budgetId, ids)
        }

    suspend fun ensureActivityTransactionsLoaded(budgetId: String) {
        if (activityTransactionPageBudgetId != budgetId) {
            loadMoreActivityTransactions(budgetId, reset = true)
        } else if (activityTransactionRecords.isEmpty() && hasMoreActivityTransactions && activityTransactionPageError == null) {
            loadMoreActivityTransactions(budgetId)
        }
    }

    fun cachedAccountActivity(
        budgetId: String,
        accountId: String,
    ): AccountActivitySnapshot? = accountActivitySnapshots["$budgetId\u001f$accountId"]

    fun cacheAccountActivity(
        budgetId: String,
        accountId: String,
        snapshot: AccountActivitySnapshot,
    ) {
        if (budgetId.isBlank() || accountId.isBlank()) return
        accountActivitySnapshots["$budgetId\u001f$accountId"] = snapshot
        while (accountActivitySnapshots.size > CACHED_ACCOUNT_ACTIVITY_LIMIT) {
            accountActivitySnapshots.remove(accountActivitySnapshots.keys.first())
        }
    }

    private val accountActivitySnapshots = linkedMapOf<String, AccountActivitySnapshot>()

    /** Forgets the loaded activity pages, for sign-out or switching budgets. */
    fun reset() {
        val heldSomething =
            activityTransactionPageBudgetId.isNotEmpty() || activityTransactionRecords.isNotEmpty() || isLoadingActivityTransactions
        activityTransactionRecords = emptyList()
        activityTransactionRecordsVersion += 1
        activityTransactionPageBudgetId = ""
        if (heldSomething) activityTransactionPageGeneration += 1
        activityTransactionPageError = null
        hasMoreActivityTransactions = false
        accountActivitySnapshots.clear()
        window.reset()
        searchPreparation.cancel()
        searchWindow.cancel()
    }
}
