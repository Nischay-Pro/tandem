package app.tandemforactual.ui.core.session

import app.tandemforactual.api.client.AuthenticatedDevice
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.data.store.AppPreferencesStore
import app.tandemforactual.data.store.BudgetSyncCoordinator
import app.tandemforactual.data.store.BudgetSyncSummary
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.ReadOnlyReason
import app.tandemforactual.data.store.WriteLock
import app.tandemforactual.data.store.readPendingWrites
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.session.budget.BudgetEditQueue
import app.tandemforactual.ui.core.session.conflicts.ConflictController
import app.tandemforactual.ui.core.session.feedback.BudgetActionRunner
import app.tandemforactual.ui.core.session.insights.InsightsController
import app.tandemforactual.ui.core.session.planning.PlanningController
import app.tandemforactual.ui.core.session.schedules.ScheduleActionController
import kotlinx.coroutines.CoroutineScope

/**
 * The shared core of the session that feature controllers rely on: the server client, local storage, sync and the
 * action feedback shown to the person. Controllers depend on this instead of the whole session.
 */
internal interface SessionHost :
    SessionFeedbackHost,
    SessionRecordsHost {
    val apiClient: TandemApiClient
    val repository: LocalBudgetRepository?
    val sessionScope: CoroutineScope
    val authenticatedDevice: AuthenticatedDevice?
    val isAuthenticated: Boolean
    val isSyncing: Boolean
    val isSigningOut: Boolean
    var isServerReachable: Boolean
    val syncError: UiText?
    val nowEpochMillis: () -> Long
    val currentDateIso: () -> String

    /** Budget passwords entered this session, kept in memory only, so queued work can be sent later. */
    val scheduleActionEncryptionPasswords: MutableMap<String, String>

    val budgetQueue: BudgetEditQueue
    val schedules: ScheduleActionController
    val planning: PlanningController
    val insights: InsightsController
    val conflicts: ConflictController
    val syncCoordinator: BudgetSyncCoordinator?
    val preferencesStore: AppPreferencesStore?
    val budgetMutationQueuePersistence: BudgetMutationQueuePersistence?
    val writeLock: WriteLock

    /** Where an edit of a budget may be queued; null while it's an encrypted one that's locked. */
    val queueStorageFor: (budgetId: String) -> BudgetMutationQueuePersistence?

    /** Budgets on this device the server no longer has; their queued edits wait here instead of being sent. */
    val replacedBudgets: ReplacedBudgets

    fun missingServerFeature(kind: BudgetReorderKind): String?

    /** Reads what only the copy of [budgetId] holds, right after something was saved there without a sync. */
    val readUnsentInCopy: suspend (String) -> Unit

    fun markServerReachable(reachable: Boolean) {
        isServerReachable = reachable
    }

    suspend fun synchronize(
        budgetId: String,
        encryptionPassword: String?,
        sendQueuedWrites: Boolean = true,
        reconcileUncertainOperationId: String? = null,
        retryQueuedBudgetMutations: Boolean = true,
        background: Boolean = false,
    ): BudgetSyncSummary?
}

internal interface SessionFeedbackHost {
    val feedback: BudgetActionRunner
    val isPerformingBudgetAction: Boolean
    val budgetActionMessage: UiText?
    var transactionWriteMessage: UiText?
    var isSavingTransaction: Boolean

    fun markSavingTransaction(saving: Boolean) {
        isSavingTransaction = saving
    }

    fun reportBudgetActionMessage(message: UiText?) {
        feedback.budgetActionMessage = message
    }

    fun reportTransactionWriteMessage(message: UiText?) {
        transactionWriteMessage = message
    }

    fun clearTransactionWriteMessage()

    fun refuseWriteInReadOnlyMode(): Boolean

    /** Tells the person a change wasn't saved because the budget is read-only. */
    fun reportReadOnly(reason: ReadOnlyReason)

    suspend fun <T> withoutBudgetActionFeedback(action: suspend () -> T): T = feedback.withoutBudgetActionFeedback(action)
}

internal interface SessionRecordsHost {
    var pendingWrites: List<OutboxOperationEntity>
    val accountRecords: List<BudgetRecordEntity>
    val categoryRecords: List<BudgetRecordEntity>
    val categoryGroupRecords: List<BudgetRecordEntity>
    var payeeRecords: List<BudgetRecordEntity>
    val storedPayeeRecords: List<BudgetRecordEntity>
    val ruleRecords: List<BudgetRecordEntity>

    suspend fun loadLocalRecords(budgetId: String)

    fun replacePayeeRecords(records: List<BudgetRecordEntity>) {
        payeeRecords = records
    }

    /** The one place the shown list of waiting writes is read back from the store. */
    suspend fun refreshPendingWrites(
        repository: LocalBudgetRepository,
        budgetId: String,
    ) {
        pendingWrites = repository.readPendingWrites(budgetId)
    }

    fun clearCachedBudgetPresentation()

    suspend fun isCurrentIdentityCacheOwner(): Boolean

    /** Runs [send] with the client to itself, as the person who owns [budgetId] here; throws when someone else is signed in. */
    suspend fun <T> sendForBudget(
        budgetId: String,
        send: suspend () -> T,
    ): T

    suspend fun activeBudgetCacheOwner(): String?

    suspend fun budgetCacheOwnerForLocalEdit(): String?
}
