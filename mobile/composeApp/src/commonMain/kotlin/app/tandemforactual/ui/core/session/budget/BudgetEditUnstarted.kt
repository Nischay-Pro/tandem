package app.tandemforactual.ui.core.session.budget

import app.tandemforactual.data.store.findWrite
import app.tandemforactual.data.store.recoverInterruptedBudgetMutations
import app.tandemforactual.ui.core.COMMITTED_STATUS
import app.tandemforactual.ui.core.CONFLICT_STATUS
import app.tandemforactual.ui.core.DISCARDED_STATUS
import app.tandemforactual.ui.core.REJECTED_STATUS
import app.tandemforactual.ui.core.SENDING_STATUS
import app.tandemforactual.ui.core.UNCERTAIN_STATUS
import app.tandemforactual.ui.core.session.QueuedBudgetReorder
import app.tandemforactual.ui.core.session.budgetMutationFailureMessage
import app.tandemforactual.ui.core.session.failHeadAfterSend
import app.tandemforactual.ui.core.session.holdForReview
import app.tandemforactual.ui.core.session.queuedMutationFailureMessage
import app.tandemforactual.ui.core.session.settleFinishedHead
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.withLock

/**
 * What to do with the head when its stored write can't be marked as sending. A finished or discarded write leaves the
 * queue quietly. One with no row at all may never have been stored, so it stays visible as failed instead of vanishing.
 */
internal suspend fun BudgetEditQueue.settleUnstartedHead(request: QueuedBudgetReorder) {
    val repository = host.repository
    val stored = repository?.findWrite(request.operationId)
    when {
        stored?.status in setOf(UNCERTAIN_STATUS, CONFLICT_STATUS) -> {
            updateBudgetReorderQueue { it.holdForReview(request, budgetMutationFailureMessage(stored?.lastErrorCode)) }
            persistCurrentBudgetReorderQueue()
        }

        stored?.status == REJECTED_STATUS -> {
            updateBudgetReorderQueue { it.failHeadAfterSend(request, budgetMutationFailureMessage(stored.lastErrorCode), true) }
            persistCurrentBudgetReorderQueue()
        }

        stored?.status in setOf(COMMITTED_STATUS, DISCARDED_STATUS) -> {
            updateBudgetReorderQueue { it.settleFinishedHead(request) }
            persistCurrentBudgetReorderQueue()
        }

        repository != null && stored == null -> {
            updateBudgetReorderQueue { it.failHeadAfterSend(request, queuedMutationFailureMessage(request.kind, null), false) }
            persistCurrentBudgetReorderQueue()
        }

        stored?.status == SENDING_STATUS -> {
            repository.recoverInterruptedBudgetMutations { editSavedOnDevice(it) }
        }

        else -> {
            delay(BEGIN_MUTATION_RETRY_MILLIS)
        }
    }
}

/**
 * A request left `sending` by a sender that was cancelled is nobody's now, and the queue would wait on it for ever. Holding
 * the send lock means no other sender owns one, so those go back to the queue when the device's copy can say what it
 * saved, and to review otherwise.
 */
internal suspend fun BudgetEditQueue.recoverUnownedSends() {
    sendMutex.withLock { host.repository?.recoverInterruptedBudgetMutations { editSavedOnDevice(it) } }
}

internal const val BEGIN_MUTATION_RETRY_MILLIS = 100L
