package app.tandemforactual.ui.core.session

import androidx.compose.runtime.snapshotFlow
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.UNCATEGORIZED_WINDOW
import app.tandemforactual.data.store.observeUncategorizedCount
import app.tandemforactual.data.store.observeUncategorizedTransactions
import app.tandemforactual.ui.core.state.TransactionItem
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

internal suspend fun TandemMobileSession.observeUncategorizedOf(
    localRepository: LocalBudgetRepository,
    budgetId: String,
) = coroutineScope {
    launch {
        snapshotFlow { reviewSkipped }.collectLatest { skipped ->
            localRepository
                .observeUncategorizedTransactions(budgetId, UNCATEGORIZED_WINDOW + skipped)
                .collect { uncategorizedTransactionRecords = it }
        }
    }
    launch {
        localRepository.observeUncategorizedCount(budgetId).collect {
            uncategorizedCount = it.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
        }
    }
}

/** How many transactions wait for review: the session counts them all, [read] is only the newest few. */
internal fun TandemMobileSession.waitingToReview(read: List<TransactionItem>): Int = maxOf(uncategorizedCount, read.size)

/** Keeps [skipped] more cards than the newest few read while the review is open; it only grows until the review closes. */
internal fun TandemMobileSession.widenReviewWindow(skipped: Int) {
    reviewSkipped = maxOf(reviewSkipped, skipped)
}

/** Back to reading only the newest few. */
internal fun TandemMobileSession.closeReviewWindow() {
    reviewSkipped = 0
}
