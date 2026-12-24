package app.tandemforactual.ui.core.session

import androidx.compose.runtime.snapshotFlow
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.UNCATEGORIZED_WINDOW
import app.tandemforactual.data.store.observeUncategorizedCount
import app.tandemforactual.data.store.observeUncategorizedTransactions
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
