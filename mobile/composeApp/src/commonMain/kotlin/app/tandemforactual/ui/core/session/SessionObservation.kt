package app.tandemforactual.ui.core.session

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.data.store.findRecord
import app.tandemforactual.data.store.hasCachedSnapshot
import app.tandemforactual.data.store.observeBudgetDisplaySettings
import app.tandemforactual.data.store.observeClearedAccountBalance
import app.tandemforactual.data.store.observePendingWrites
import app.tandemforactual.data.store.observeRecentRecords
import app.tandemforactual.data.store.observeRecentTransactionsForAccount
import app.tandemforactual.data.store.observeRecord
import app.tandemforactual.data.store.observeRecordIds
import app.tandemforactual.data.store.observeRecords
import app.tandemforactual.data.store.observeSearchableTransactions
import app.tandemforactual.data.store.observeSyncState
import app.tandemforactual.data.store.observeTransactionCount
import app.tandemforactual.data.store.observeUncategorizedCount
import app.tandemforactual.data.store.observeUncategorizedTransactions
import app.tandemforactual.data.store.observeWaitingActivity
import app.tandemforactual.data.store.readBudgetDisplaySettings
import app.tandemforactual.data.store.recentPayeeIds
import app.tandemforactual.ui.core.ACCOUNT_GROUP_RECORD
import app.tandemforactual.ui.core.ACCOUNT_RECORD
import app.tandemforactual.ui.core.BUDGET_MONTH_RECORD
import app.tandemforactual.ui.core.CATEGORY_GROUP_RECORD
import app.tandemforactual.ui.core.CATEGORY_RECORD
import app.tandemforactual.ui.core.CONFLICT_STATUS
import app.tandemforactual.ui.core.PAYEE_FIELD
import app.tandemforactual.ui.core.RULE_RECORD
import app.tandemforactual.ui.core.SCHEDULE_RECORD
import app.tandemforactual.ui.core.TRANSACTION_RECORD
import app.tandemforactual.ui.core.session.budget.payeeRecordsWithPendingCreates
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch

internal suspend fun TandemMobileSession.findConflictRecords(
    budgetId: String,
    writes: List<OutboxOperationEntity>,
): Map<String, BudgetRecordEntity> {
    val localRepository = repository ?: return emptyMap()
    val records = mutableMapOf<String, BudgetRecordEntity>()
    writes.filter { it.status == CONFLICT_STATUS }.forEach { operation ->
        localRepository.findRecord(budgetId, operation.recordType, operation.recordId)?.let { record ->
            records[operation.recordId] = record
        }
    }
    return records
}

internal fun TandemMobileSession.observeAccountActivityRecords(
    budgetId: String,
    accountId: String,
    limit: Int = 100,
    offset: Int = 0,
): Flow<List<BudgetRecordEntity>>? = repository?.observeRecentTransactionsForAccount(budgetId, accountId, limit, offset)

internal fun TandemMobileSession.observeClearedAccountBalance(
    budgetId: String,
    accountId: String,
): Flow<Long>? = repository?.observeClearedAccountBalance(budgetId, accountId)

internal suspend fun TandemMobileSession.observeLocalRecords(budgetId: String) {
    observedBudgetId = budgetId
    if (recordsBudgetId.isNotEmpty() && recordsBudgetId != budgetId) clearBudgetRecordLists()
    recordsBudgetId = budgetId
    dropErrorsOfOtherBudgets(budgetId)
    isLoadingAccountRecords = repository != null
    try {
        observeLocalRecordsOf(budgetId)
    } finally {
        if (observedBudgetId == budgetId) {
            observedBudgetId = ""
            isLoadingAccountRecords = false
        }
    }
}

private fun TandemMobileSession.dropErrorsOfOtherBudgets(budgetId: String) {
    val shown = syncPresentation.shownFor(budgetId)
    if (shown == syncPresentation) return
    syncPresentation = shown
    budgetPasswordRejection = null
}

private suspend fun TandemMobileSession.observeLocalRecordsOf(budgetId: String) {
    val localRepository = repository ?: return
    if (!mayShowBudget(budgetId)) {
        clearCachedBudgetPresentation()
        return
    }
    cachedSnapshotBudgetId = budgetId
    hasCachedSnapshot = localRepository.hasCachedSnapshot(budgetId)
    budgetDisplaySettingsBudgetId = budgetId
    budgetDisplaySettings = localRepository.readBudgetDisplaySettings(budgetId)
    coroutineScope {
        launch { localRepository.observeBudgetDisplaySettings(budgetId).collect { budgetDisplaySettings = it } }
        launch {
            localRepository.observeRecentRecords(budgetId, TRANSACTION_RECORD, RECENT_TRANSACTION_COUNT).collect { transactionRecords = it }
        }
        launch {
            localRepository.observeUncategorizedTransactions(budgetId).collect { uncategorizedTransactionRecords = it }
        }
        launch {
            localRepository.observeUncategorizedCount(budgetId).collect {
                uncategorizedCount = it.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
            }
        }
        launch {
            localRepository.observeTransactionCount(budgetId).collect {
                cachedTransactionCount = it.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
            }
        }
        launch {
            localRepository.observeRecords(budgetId, ACCOUNT_RECORD).collect {
                accountRecords = it
                isLoadingAccountRecords = false
            }
        }
        launch { localRepository.observeRecords(budgetId, ACCOUNT_GROUP_RECORD).collect { accountGroupRecords = it } }
        launch { localRepository.observeRecords(budgetId, SCHEDULE_RECORD).collect { scheduleRecords = it } }
        launch { localRepository.observeRecords(budgetId, RULE_RECORD).collect { ruleRecords = it } }
        launch {
            localRepository
                .observeRecords(
                    budgetId,
                    PAYEE_FIELD,
                ).collect { payeeRecords = budgetQueue.payeeRecordsWithPendingCreates(budgetId, it) }
        }
        launch { localRepository.observeRecords(budgetId, CATEGORY_RECORD).collect { categoryRecords = it } }
        launch { localRepository.observeRecords(budgetId, CATEGORY_GROUP_RECORD).collect { categoryGroupRecords = it } }
        launch { localRepository.observeRecordIds(budgetId, BUDGET_MONTH_RECORD).collect { budgetMonthIds = it } }
        launch {
            localRepository.observePendingWrites(budgetId).collect { writes ->
                pendingWrites = writes
                conflictRecordsByRecordId = findConflictRecords(budgetId, writes)
            }
        }
        launch { localRepository.observeSyncState(budgetId).collect { localSyncState = it } }
        launch {
            localRepository.observeWaitingActivity(budgetId).collect {
                waitingActivity = it
                waitingActivityBudgetId = budgetId
            }
        }
        with(planning) { observe(budgetId) }
    }
}

internal suspend fun TandemMobileSession.observeSelectedBudgetMonth(
    budgetId: String,
    monthId: String,
) {
    val observationKey = "$budgetId/$monthId"
    selectedBudgetMonthObservationKey = observationKey
    selectedBudgetMonthRecord = null
    isLoadingSelectedBudgetMonth = true
    val localRepository = repository?.takeIf { budgetId.isNotBlank() && monthId.isNotBlank() && mayShowBudget(budgetId) }
    if (localRepository == null) {
        isLoadingSelectedBudgetMonth = false
        return
    }
    localRepository.observeRecord(budgetId, BUDGET_MONTH_RECORD, monthId).collect { record ->
        if (selectedBudgetMonthObservationKey == observationKey) {
            selectedBudgetMonthRecord = record
            isLoadingSelectedBudgetMonth = false
        }
    }
}

internal suspend fun TandemMobileSession.observeActivitySearchRecords(budgetId: String) {
    val localRepository = repository
    if (localRepository == null || budgetId.isBlank()) {
        activitySearchRecords = emptyList()
        activitySearchRecordsBudgetId = budgetId
        return
    }
    if (!mayShowBudget(budgetId)) {
        activitySearchRecords = emptyList()
        activitySearchRecordsBudgetId = budgetId
        return
    }
    if (activitySearchRecordsBudgetId != budgetId) {
        activitySearchRecords = emptyList()
        activitySearchRecordsBudgetId = budgetId
    }
    localRepository.observeSearchableTransactions(budgetId).collect { records ->
        if (records != activitySearchRecords) activitySearchRecords = records
    }
}

internal suspend fun TandemMobileSession.recentPayeeIds(budgetId: String): List<String> =
    runCatching { repository?.recentPayeeIds(budgetId, RECENT_PAYEE_COUNT) }.getOrNull().orEmpty()

internal suspend fun TandemMobileSession.budgetMonthBody(
    budgetId: String,
    monthId: String,
): String? = repository?.findRecord(budgetId, BUDGET_MONTH_RECORD, monthId)?.let { it.localJson ?: it.remoteJson }

/** Whether the observed records all belong to this budget, so its screens can show without filling in piece by piece. */
internal fun TandemMobileSession.hasLoadedBudget(budgetId: String): Boolean =
    localSyncState?.budgetId == budgetId &&
        listOf(accountRecords, categoryRecords, transactionRecords, scheduleRecords).all { records ->
            records.all {
                it.budgetId ==
                    budgetId
            }
        }

private const val RECENT_TRANSACTION_COUNT = 50

private const val RECENT_PAYEE_COUNT = 5
