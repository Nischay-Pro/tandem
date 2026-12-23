package app.tandemforactual.ui.core.session

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import app.tandemforactual.data.store.countTransactions
import app.tandemforactual.data.store.findRecentRecords
import app.tandemforactual.data.store.findRecordIds
import app.tandemforactual.data.store.findRecords
import app.tandemforactual.data.store.findUncategorizedTransactions
import app.tandemforactual.data.store.hasCachedSnapshot
import app.tandemforactual.data.store.readBudgetDisplaySettings
import app.tandemforactual.data.store.readPendingWrites
import app.tandemforactual.data.store.readSyncState
import app.tandemforactual.ui.core.ACCOUNT_GROUP_RECORD
import app.tandemforactual.ui.core.ACCOUNT_RECORD
import app.tandemforactual.ui.core.BUDGET_MONTH_RECORD
import app.tandemforactual.ui.core.CATEGORY_GROUP_RECORD
import app.tandemforactual.ui.core.CATEGORY_RECORD
import app.tandemforactual.ui.core.PAYEE_RECORD
import app.tandemforactual.ui.core.RULE_RECORD
import app.tandemforactual.ui.core.SCHEDULE_RECORD
import app.tandemforactual.ui.core.TRANSACTION_RECORD
import app.tandemforactual.ui.core.session.budget.payeeRecordsWithPendingCreates

internal fun TandemMobileSession.isObservedBudget(budgetId: String): Boolean =
    if (observedBudgetId.isEmpty()) recordsBudgetId.isEmpty() || recordsBudgetId == budgetId else observedBudgetId == budgetId

/** Only the open budget's password is refused here: the lock screen forgets the saved one of whichever budget is open. */
internal fun TandemMobileSession.reportPasswordRejection(
    budgetId: String,
    errorCode: String?,
) {
    if (isObservedBudget(budgetId)) budgetPasswordRejection = errorCode.takeIf { it in BUDGET_PASSWORD_ERROR_CODES }
}

internal suspend fun TandemMobileSession.loadCachedBudgetRecords(budgetId: String) {
    if (!isObservedBudget(budgetId)) return
    val localRepository = repository ?: return
    if (!mayShowBudget(budgetId)) {
        clearCachedBudgetPresentation()
        return
    }
    recordsBudgetId = budgetId
    cachedSnapshotBudgetId = budgetId
    hasCachedSnapshot = localRepository.hasCachedSnapshot(budgetId)
    budgetDisplaySettingsBudgetId = budgetId
    budgetDisplaySettings = localRepository.readBudgetDisplaySettings(budgetId)
    localSyncState = localRepository.readSyncState(budgetId)
    transactionRecords = localRepository.findRecentRecords(budgetId, TRANSACTION_RECORD, limit = 50)
    uncategorizedTransactionRecords = localRepository.findUncategorizedTransactions(budgetId)
    cachedTransactionCount = localRepository.countTransactions(budgetId).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
    accountRecords = localRepository.findRecords(budgetId, ACCOUNT_RECORD)
    accountGroupRecords = localRepository.findRecords(budgetId, ACCOUNT_GROUP_RECORD)
    scheduleRecords = localRepository.findRecords(budgetId, SCHEDULE_RECORD)
    ruleRecords = localRepository.findRecords(budgetId, RULE_RECORD)
    payeeRecords = budgetQueue.payeeRecordsWithPendingCreates(budgetId, localRepository.findRecords(budgetId, PAYEE_RECORD))
    categoryRecords = localRepository.findRecords(budgetId, CATEGORY_RECORD)
    categoryGroupRecords = localRepository.findRecords(budgetId, CATEGORY_GROUP_RECORD)
    budgetMonthIds = localRepository.findRecordIds(budgetId, BUDGET_MONTH_RECORD)
    pendingWrites = localRepository.readPendingWrites(budgetId)
    conflictRecordsByRecordId = findConflictRecords(budgetId, pendingWrites)
    activity.refreshActivityTransactionPages(budgetId)
}

internal fun TandemMobileSession.clearCachedBudgetRecords() {
    budgets = emptyList()
    cachedBudgets = emptyList()
    heldBudgets = emptyList()
    abandonedBudgetIds = emptySet()
    hiddenSyncFailures = emptySet()
    budgetCatalogLoaded = false
    budgetCatalogVersion += 1
    hasCachedSnapshot = false
    cachedSnapshotBudgetId = ""
    clearBudgetRecordLists()
}

/** Forgets every record list of the budget they were loaded for, so nothing of it shows under another budget. */
internal fun TandemMobileSession.clearBudgetRecordLists() {
    recordsBudgetId = ""
    localSyncState = null
    budgetDisplaySettings = null
    budgetDisplaySettingsBudgetId = null
    transactionRecords = emptyList()
    uncategorizedTransactionRecords = emptyList()
    activity.reset()
    activitySearchRecords = emptyList()
    activitySearchRecordsBudgetId = ""
    payeeRecords = emptyList()
    categoryRecords = emptyList()
    categoryGroupRecords = emptyList()
    budgetMonthIds = emptyList()
    selectedBudgetMonthRecord = null
    isLoadingSelectedBudgetMonth = false
    selectedBudgetMonthObservationKey = ""
    accountRecords = emptyList()
    accountGroupRecords = emptyList()
    scheduleRecords = emptyList()
    ruleRecords = emptyList()
    pendingWrites = emptyList()
    conflictRecordsByRecordId = emptyMap()
    cachedTransactionCount = 0
    syncedTransactionCount = 0
}
