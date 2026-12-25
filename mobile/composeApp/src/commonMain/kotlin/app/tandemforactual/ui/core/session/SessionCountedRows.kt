package app.tandemforactual.ui.core.session

import app.tandemforactual.data.store.observeRecordChanges
import kotlinx.coroutines.flow.conflate

/** Counts each settled change to the stored records, so counting rereads [budgetId]'s transactions; none are kept here. */
internal suspend fun TandemMobileSession.observeCountedRows(budgetId: String) {
    val localRepository = repository
    if (localRepository == null || budgetId.isBlank() || !mayShowBudget(budgetId)) return
    localRepository.observeRecordChanges(budgetId).conflate().collect {
        countedRowsBudgetId = budgetId
        countedRowsVersion += 1
    }
}
