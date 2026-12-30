package app.tandemforactual.ui.core.session.budget

import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.LocalOperationConflictException
import app.tandemforactual.data.store.LocalWriteAction
import app.tandemforactual.data.store.LocalWriteRequest
import app.tandemforactual.data.store.enqueueWrites
import app.tandemforactual.data.store.findRecordsByIds
import app.tandemforactual.data.store.hasWaitingPart
import app.tandemforactual.data.store.observeClearedAccountBalance
import app.tandemforactual.data.store.readPendingWritesFor
import app.tandemforactual.data.store.syncedPartIds
import app.tandemforactual.ui.core.CLEARED_FIELD
import app.tandemforactual.ui.core.RECONCILED_FIELD
import app.tandemforactual.ui.core.TRANSACTION_RECORD
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.conflictMessage
import app.tandemforactual.ui.core.session.localStorageFailureMessage
import app.tandemforactual.ui.core.session.recoverExpected
import app.tandemforactual.ui.core.session.storageSwappedSinceAsked
import app.tandemforactual.ui.core.session.toProjection
import app.tandemforactual.ui.core.session.transactions.currentBody
import app.tandemforactual.ui.core.session.transactions.splitParentOf
import app.tandemforactual.ui.core.session.transactions.waitingDeleteIds
import app.tandemforactual.ui.core.state.booleanValue
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_reconcile_balance_changed
import app.tandemforactual.ui.generated.resources.session_reconcile_no_changes
import app.tandemforactual.ui.generated.resources.session_reconcile_nothing
import app.tandemforactual.ui.generated.resources.session_reconcile_queue_failed
import app.tandemforactual.ui.generated.resources.session_reconcile_read_failed
import app.tandemforactual.ui.generated.resources.session_reconcile_saved
import app.tandemforactual.ui.generated.resources.session_reconcile_sign_in_first
import app.tandemforactual.ui.generated.resources.session_reconcile_sync_pending_first
import kotlin.uuid.Uuid
import kotlinx.coroutines.flow.first
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import org.jetbrains.compose.resources.StringResource

/** Reconciles the ticked transactions, together with the confirmed [adjustment] when the balances didn't match. */
internal suspend fun BudgetEdits.markTransactionsReconciled(
    budgetId: String,
    accountId: String,
    transactionIds: Set<String>,
    clearedChoices: Map<String, Boolean>,
    adjustment: ReconcileAdjustment? = null,
): Boolean {
    host.reportTransactionWriteMessage(null)
    val ids = transactionIds.filter(String::isNotBlank).distinct()
    val localRepository = host.repository.takeUnless { host.storageSwappedSinceAsked() }
    val nothingToSave = ids.isEmpty() && adjustment == null
    val ready = !host.refuseWriteInReadOnlyMode() && canReconcile(localRepository, budgetId, nothingToSave) && !host.isSavingTransaction
    if (!ready || localRepository == null) return false
    host.markSavingTransaction(true)
    return try {
        recoverExpected({ saveReconcile(localRepository, budgetId, accountId, ids, clearedChoices, adjustment) }) { error ->
            if (error is LocalOperationConflictException) {
                host.reportTransactionWriteMessage(conflictMessage(error))
            } else {
                host.reportTransactionWriteMessage(localStorageFailureMessage(error, uiText(Res.string.session_reconcile_queue_failed)))
            }
            false
        }
    } finally {
        host.markSavingTransaction(false)
    }
}

private fun BudgetEdits.canReconcile(
    localRepository: LocalBudgetRepository?,
    budgetId: String,
    nothingToSave: Boolean,
): Boolean {
    val refusal =
        when {
            localRepository == null || !host.isAuthenticated || budgetId.isBlank() -> Res.string.session_reconcile_sign_in_first
            nothingToSave -> Res.string.session_reconcile_nothing
            else -> null
        }
    refusal?.let { host.reportTransactionWriteMessage(uiText(it)) }
    return refusal == null
}

private class ReconcilePlan(
    val requests: List<LocalWriteRequest>,
    val refusal: StringResource?,
)

private suspend fun BudgetEdits.planReconcile(
    localRepository: LocalBudgetRepository,
    budgetId: String,
    accountId: String,
    ids: List<String>,
    clearedChoices: Map<String, Boolean>,
): ReconcilePlan {
    val picked = localRepository.findRecordsByIds(budgetId, TRANSACTION_RECORD, ids).associateBy(BudgetRecordEntity::recordId)
    val wholes = ids.map { id -> id to picked[id]?.let { localRepository.wholeTransaction(budgetId, it) } }
    val choices = wholes.associate { (id, whole) -> (whole?.recordId ?: id) to (clearedChoices[whole?.recordId] ?: clearedChoices[id]) }
    val whole = wholes.mapNotNull { it.second }
    val waitingDeletes =
        localRepository.readPendingWritesFor(budgetId, TRANSACTION_RECORD, whole.flatMap { it.syncedPartIds() }).waitingDeleteIds()
    val recordsById = whole.filterNot { it.hasWaitingPart(waitingDeletes) }.associateBy { it.recordId }
    val requests = mutableListOf<LocalWriteRequest>()
    val refusal =
        choices
            .asSequence()
            .map { (id, choice) -> reconcileStep(budgetId, accountId, id, recordsById[id], choice) }
            .onEach { if (it is ReconcileStep.Write) requests += it.request }
            .firstNotNullOfOrNull { it as? ReconcileStep.Refused }
            ?.message
    return ReconcilePlan(requests, refusal)
}

/** Whether the ticked transactions can be reconciled now; says why not if they can't, before any adjustment is asked about. */
internal suspend fun BudgetEdits.canReconcileTicked(
    budgetId: String,
    accountId: String,
    transactionIds: Set<String>,
    clearedChoices: Map<String, Boolean>,
): Boolean {
    host.reportTransactionWriteMessage(null)
    val localRepository = host.repository ?: return true
    val ids = transactionIds.filter(String::isNotBlank).distinct()
    val refusal = planReconcile(localRepository, budgetId, accountId, ids, clearedChoices).refusal
    refusal?.let { host.reportTransactionWriteMessage(uiText(it)) }
    return refusal == null
}

private suspend fun BudgetEdits.saveReconcile(
    localRepository: LocalBudgetRepository,
    budgetId: String,
    accountId: String,
    ids: List<String>,
    clearedChoices: Map<String, Boolean>,
    adjustment: ReconcileAdjustment?,
): Boolean {
    val plan = planReconcile(localRepository, budgetId, accountId, ids, clearedChoices)
    val requests = plan.requests.toMutableList()
    val refusal = plan.refusal ?: adjustment?.let { localRepository.staleAdjustment(budgetId, accountId, it) }
    adjustment?.let { requests += reconcileAdjustmentWrite(budgetId, accountId, it) }
    return when {
        refusal != null -> {
            host.reportTransactionWriteMessage(uiText(refusal))
            false
        }

        requests.isEmpty() -> {
            host.reportTransactionWriteMessage(uiText(Res.string.session_reconcile_no_changes))
            true
        }

        else -> {
            localRepository.enqueueWrites(requests)
            host.reportTransactionWriteMessage(uiText(Res.string.session_reconcile_saved))
            host.loadLocalRecords(budgetId)
            true
        }
    }
}

/** The split [record] is a part of, or [record] itself. Actual clears and reconciles a split with all its parts, never a part alone. */
private suspend fun LocalBudgetRepository.wholeTransaction(
    budgetId: String,
    record: BudgetRecordEntity,
): BudgetRecordEntity = record.currentBody()?.let { splitParentOf(budgetId, record, it) } ?: record

/** Refuses a difference worked out from a cleared balance that has since changed, so it can't be added twice. */
private suspend fun LocalBudgetRepository.staleAdjustment(
    budgetId: String,
    accountId: String,
    adjustment: ReconcileAdjustment,
): StringResource? =
    Res.string.session_reconcile_balance_changed.takeIf {
        observeClearedAccountBalance(budgetId, accountId).first() != adjustment.clearedBalanceMinor
    }

private sealed interface ReconcileStep {
    class Write(
        val request: LocalWriteRequest,
    ) : ReconcileStep

    data object Unchanged : ReconcileStep

    class Refused(
        val message: StringResource,
    ) : ReconcileStep
}

private fun BudgetEdits.reconcileStep(
    budgetId: String,
    accountId: String,
    transactionId: String,
    record: BudgetRecordEntity?,
    clearedChoice: Boolean?,
): ReconcileStep {
    val reconcilable = record?.takeIf { it.isSyncedTransactionIn(accountId) }
    val baseJson = reconcilable?.remoteJson
    val revision = reconcilable?.remoteRevision
    if (baseJson == null || revision.isNullOrBlank()) return ReconcileStep.Refused(Res.string.session_reconcile_sync_pending_first)
    val base =
        runCatching { Json.parseToJsonElement(baseJson).jsonObject }.getOrNull()
            ?: return ReconcileStep.Refused(Res.string.session_reconcile_read_failed)
    val currentlyCleared = base.booleanValue(CLEARED_FIELD) == true
    val shouldBeCleared = clearedChoice ?: currentlyCleared
    return when {
        base.booleanValue(RECONCILED_FIELD) == true -> {
            ReconcileStep.Unchanged
        }

        currentlyCleared == shouldBeCleared && !shouldBeCleared -> {
            ReconcileStep.Unchanged
        }

        else -> {
            ReconcileStep.Write(
                reconcileWriteRequest(budgetId, transactionId, base, revision, baseJson, currentlyCleared, shouldBeCleared),
            )
        }
    }
}

private fun BudgetRecordEntity.isSyncedTransactionIn(accountId: String): Boolean =
    !localDeleted && !remoteDeleted && this.accountId == accountId && localJson == null

private fun BudgetEdits.reconcileWriteRequest(
    budgetId: String,
    transactionId: String,
    base: JsonObject,
    revision: String,
    baseJson: String,
    currentlyCleared: Boolean,
    shouldBeCleared: Boolean,
): LocalWriteRequest {
    val patch =
        buildJsonObject {
            if (currentlyCleared != shouldBeCleared) put(CLEARED_FIELD, shouldBeCleared)
            if (shouldBeCleared) put(RECONCILED_FIELD, true)
        }
    val optimistic = JsonObject(base + patch)
    val operationId = Uuid.random().toString()
    return LocalWriteRequest(
        operationId = operationId,
        idempotencyKey = operationId,
        budgetId = budgetId,
        recordType = TRANSACTION_RECORD,
        recordId = transactionId,
        action = LocalWriteAction.UPDATE,
        baseRevision = revision,
        baseSnapshotJson = baseJson,
        patchJson = patch.toString(),
        optimisticJson = optimistic.toString(),
        createdAtEpochMs = host.nowEpochMillis(),
        optimisticProjection = optimistic.toProjection(),
    )
}
