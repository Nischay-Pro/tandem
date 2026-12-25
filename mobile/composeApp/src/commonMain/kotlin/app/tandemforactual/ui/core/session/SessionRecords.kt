package app.tandemforactual.ui.core.session

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.data.database.BudgetSyncStateEntity
import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.data.store.BudgetDisplaySettings
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.countTransactions
import app.tandemforactual.data.store.countUncategorized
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

/** Whether the record lists hold [budgetId]'s names and rows, so lists built from them can't name a missing account or payee while they load. */
internal fun TandemMobileSession.showsBudget(budgetId: String): Boolean =
    budgetId.isNotBlank() && recordsBudgetId == budgetId && !isLoadingAccountRecords

internal suspend fun TandemMobileSession.loadCachedBudgetRecords(budgetId: String) {
    if (!isObservedBudget(budgetId)) return
    val localRepository = repository ?: return
    if (!mayShowBudget(budgetId)) {
        clearCachedBudgetPresentation()
        return
    }
    val loaded = readBudgetRecords(localRepository, budgetId)
    if (!isObservedBudget(budgetId)) return
    Snapshot.withMutableSnapshot {
        cachedSnapshotBudgetId = budgetId
        hasCachedSnapshot = loaded.hasCachedSnapshot
        budgetDisplaySettingsBudgetId = budgetId
        budgetDisplaySettings = loaded.displaySettings
        localSyncState = loaded.syncState
        transactionRecords = loaded.transactions
        uncategorizedTransactionRecords = loaded.uncategorized
        uncategorizedCount = loaded.uncategorizedCount
        cachedTransactionCount = loaded.transactionCount
        accountRecords = loaded.accounts
        accountGroupRecords = loaded.accountGroups
        scheduleRecords = loaded.schedules
        ruleRecords = loaded.rules
        payeeRecords = loaded.payees
        categoryRecords = loaded.categories
        categoryGroupRecords = loaded.categoryGroups
        budgetMonthIds = loaded.monthIds
        pendingWrites = loaded.writes
        conflictRecordsByRecordId = loaded.conflicts
    }
    activity.refreshActivityTransactionPages(budgetId)
    activity.window.refresh(budgetId)
    activity.searchPreparation.start()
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
    counting.clear()
    recordsBudgetId = ""
    localSyncState = null
    budgetDisplaySettings = null
    budgetDisplaySettingsBudgetId = null
    transactionRecords = emptyList()
    uncategorizedTransactionRecords = emptyList()
    uncategorizedCount = 0
    activity.reset()
    activitySearchRecords = emptyList()
    activitySearchRecordsBudgetId = ""
    countedRowsBudgetId = ""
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

private class LoadedBudgetRecords(
    val hasCachedSnapshot: Boolean,
    val displaySettings: BudgetDisplaySettings?,
    val syncState: BudgetSyncStateEntity?,
    val transactions: List<BudgetRecordEntity>,
    val uncategorized: List<BudgetRecordEntity>,
    val uncategorizedCount: Int,
    val transactionCount: Int,
    val accounts: List<BudgetRecordEntity>,
    val accountGroups: List<BudgetRecordEntity>,
    val schedules: List<BudgetRecordEntity>,
    val rules: List<BudgetRecordEntity>,
    val payees: List<BudgetRecordEntity>,
    val categories: List<BudgetRecordEntity>,
    val categoryGroups: List<BudgetRecordEntity>,
    val monthIds: List<String>,
    val writes: List<OutboxOperationEntity>,
    val conflicts: Map<String, BudgetRecordEntity>,
)

private suspend fun TandemMobileSession.readBudgetRecords(
    repository: LocalBudgetRepository,
    budgetId: String,
): LoadedBudgetRecords {
    val writes = repository.readPendingWrites(budgetId)
    return LoadedBudgetRecords(
        hasCachedSnapshot = repository.hasCachedSnapshot(budgetId),
        displaySettings = repository.readBudgetDisplaySettings(budgetId),
        syncState = repository.readSyncState(budgetId),
        transactions = repository.findRecentRecords(budgetId, TRANSACTION_RECORD, limit = 50),
        uncategorized = repository.findUncategorizedTransactions(budgetId),
        uncategorizedCount = repository.countUncategorized(budgetId).coerceAtMost(Int.MAX_VALUE.toLong()).toInt(),
        transactionCount = repository.countTransactions(budgetId).coerceAtMost(Int.MAX_VALUE.toLong()).toInt(),
        accounts = repository.findRecords(budgetId, ACCOUNT_RECORD),
        accountGroups = repository.findRecords(budgetId, ACCOUNT_GROUP_RECORD),
        schedules = repository.findRecords(budgetId, SCHEDULE_RECORD),
        rules = repository.findRecords(budgetId, RULE_RECORD),
        payees = budgetQueue.payeeRecordsWithPendingCreates(budgetId, repository.findRecords(budgetId, PAYEE_RECORD)),
        categories = repository.findRecords(budgetId, CATEGORY_RECORD),
        categoryGroups = repository.findRecords(budgetId, CATEGORY_GROUP_RECORD),
        monthIds = repository.findRecordIds(budgetId, BUDGET_MONTH_RECORD),
        writes = writes,
        conflicts = findConflictRecords(budgetId, writes),
    )
}
