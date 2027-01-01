package app.tandemforactual.ui.core.session.budget

import app.tandemforactual.api.client.CopyEdit
import app.tandemforactual.api.client.TandemApiException
import app.tandemforactual.api.client.budgetCopyEdit
import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.completeConfirmedWrite
import app.tandemforactual.data.store.findWrite
import app.tandemforactual.data.store.readPendingWrites
import app.tandemforactual.data.store.recoverInterruptedBudgetMutations
import app.tandemforactual.data.store.retryUncertainWrite
import app.tandemforactual.ui.core.BUDGET_MUTATION_RECORD
import app.tandemforactual.ui.core.QUEUED_STATUS
import app.tandemforactual.ui.core.TRANSACTION_RECORD
import app.tandemforactual.ui.core.UNCERTAIN_STATUS
import app.tandemforactual.ui.core.session.SessionHost
import app.tandemforactual.ui.core.session.expectedResult
import app.tandemforactual.ui.core.session.unlessSending
import kotlinx.coroutines.sync.withLock

/** What the device's copy says about [operation]; unknown when it can't be opened to tell. */
internal suspend fun SessionHost.copyEdit(
    operation: OutboxOperationEntity,
    password: String? = scheduleActionEncryptionPasswords[operation.budgetId],
): CopyEdit =
    try {
        apiClient.budgetCopyEdit(operation.budgetId, operation.operationId, password, operation.updatedAtEpochMs)
    } catch (_: TandemApiException) {
        CopyEdit.UNKNOWN
    }

internal val SAVED_IN_COPY = setOf(CopyEdit.UNSENT, CopyEdit.CONFIRMED)

/**
 * Puts every change left unsure that the device's copy saved back in the queue: the copy's next sync sends it anyway,
 * and sending it again only returns the saved outcome. One the copy doesn't have stays for review, as does everything of
 * a budget replaced in Actual, which never gets what its old copy holds. Skipped while a change is being sent.
 */
internal suspend fun BudgetEditQueue.followCopy(budgetId: String) {
    val repository = host.repository ?: return
    if (budgetId in host.replacedBudgets) return
    val unsure = repository.readPendingWrites(budgetId).filter { it.status == UNCERTAIN_STATUS }
    var requeued = 0
    sendMutex.unlessSending { requeued = unsure.count { requeueIfSaved(repository, it.operationId) } }
    if (requeued > 0) host.refreshPendingWrites(repository, budgetId)
}

private suspend fun BudgetEditQueue.requeueIfSaved(
    repository: LocalBudgetRepository,
    operationId: String,
): Boolean {
    val operation = repository.findWrite(operationId)?.takeIf { it.status == UNCERTAIN_STATUS } ?: return false
    if (host.copyEdit(operation) !in SAVED_IN_COPY) return false
    return when (operation.recordType) {
        BUDGET_MUTATION_RECORD -> {
            val request = retryRequestFor(operation)?.copy(operationId = operationId)
            request != null && requeue(repository, request, savedOnDevice = true)
        }

        TRANSACTION_RECORD -> {
            expectedResult { repository.retryUncertainWrite(operationId) }.isSuccess
        }

        else -> {
            false
        }
    }
}

/**
 * Settles every change of [budgetId] that Actual has, as the device's copy shows, so nothing sends it again. A budget
 * change is settled by sending it, which returns the saved outcome, so what it added gets its Actual id. Call it holding
 * [BudgetEditQueue.sendMutex].
 */
internal suspend fun BudgetEditQueue.settleConfirmed(
    budgetId: String,
    password: String?,
) {
    val repository = host.repository ?: return
    val confirmed = repository.readPendingWrites(budgetId).filter { host.copyEdit(it, password) == CopyEdit.CONFIRMED }
    if (confirmed.isEmpty()) return
    val (mutations, others) = confirmed.partition { it.recordType == BUDGET_MUTATION_RECORD }
    others.forEach { repository.completeConfirmedWrite(it.operationId) }
    repository.recoverInterruptedBudgetMutations { editSavedOnDevice(it) }
    if (mutations.isNotEmpty() && restoreBudgetReorderQueue()) {
        mutations.forEach { settleBySending(repository, it.operationId) }
    }
}

private suspend fun BudgetEditQueue.settleBySending(
    repository: LocalBudgetRepository,
    operationId: String,
) {
    val operation = repository.findWrite(operationId) ?: return
    val request = retryRequestFor(operation)?.copy(operationId = operationId, refreshBeforeSend = false) ?: return
    if (operation.status != QUEUED_STATUS && !requeue(repository, request, savedOnDevice = true)) return
    budgetQueuePersistenceMutex.withLock {
        val (first, rest) = budgetReorderQueueState.moves.partition { it.operationId == operationId }
        persistBudgetReorderQueueNow(budgetReorderQueueState.copy(moves = first + rest))
    }
    budgetReorderQueue.moves.firstOrNull { it.operationId == operationId }?.let { sendHeadIfStillFirst(it) }
}
