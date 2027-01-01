package app.tandemforactual.ui.core.session.budget

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import app.tandemforactual.ui.core.GROUP_FIELD
import app.tandemforactual.ui.core.GROUP_ID_COLUMN
import app.tandemforactual.ui.core.MILLIS_PER_SECOND
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.BudgetReorderKind
import app.tandemforactual.ui.core.session.BudgetReorderQueueState
import app.tandemforactual.ui.core.session.QueuedBudgetReorder
import app.tandemforactual.ui.core.session.awaitRefresh
import app.tandemforactual.ui.core.session.budget.BudgetEditQueue
import app.tandemforactual.ui.core.session.budget.BudgetEdits
import app.tandemforactual.ui.core.session.clearMessage
import app.tandemforactual.ui.core.session.complete
import app.tandemforactual.ui.core.session.completeCategoryCreate
import app.tandemforactual.ui.core.session.completeCategoryGroupCreate
import app.tandemforactual.ui.core.session.statusFor
import app.tandemforactual.ui.core.state.recordBody
import app.tandemforactual.ui.core.state.stringValue
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_queue_saved_refreshing_item
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

internal fun BudgetEditQueue.retryQueuedBudgetReorders(
    budgetId: String? = null,
    encryptionPassword: String? = null,
) {
    if (budgetId.isNullOrBlank() || encryptionPassword.isNullOrBlank()) {
        budgetReorderRetrySignal += 1
        return
    }
    host.sessionScope.launch {
        handOverPassword(budgetId, encryptionPassword)
        budgetReorderRetrySignal += 1
    }
}

/**
 * Readies the queue before a sync. A [background] one never sends what waits to try again, as a waiting change runs one
 * itself and its failure would set off the next. The others are asked for, so waiting changes are tried once even when
 * the sync fails.
 */
internal suspend fun BudgetEditQueue.prepareForSync(
    budgetId: String,
    encryptionPassword: String?,
    background: Boolean,
) {
    if (!encryptionPassword.isNullOrBlank()) handOverPassword(budgetId, encryptionPassword)
    if (!background) retryQueuedBudgetReorders()
}

/** Gives the waiting changes of [budgetId] its password, leaving the ones waiting to try again as they are. */
private suspend fun BudgetEditQueue.handOverPassword(
    budgetId: String,
    encryptionPassword: String,
) {
    updateBudgetReorderQueue { queue ->
        queue.copy(
            moves =
                queue.moves.map { move ->
                    if (move.budgetId == budgetId && move.requiresEncryptionPassword) {
                        move.copy(encryptionPassword = encryptionPassword)
                    } else {
                        move
                    }
                },
        )
    }
}

internal fun BudgetEditQueue.completeAppliedBudgetMutationAfterRefresh(
    queue: BudgetReorderQueueState,
    request: QueuedBudgetReorder,
): BudgetReorderQueueState {
    val createdGroupId =
        if (request.kind == BudgetReorderKind.CREATE_CATEGORY_GROUP) {
            host.categoryGroupRecords.firstOrNull { it.displayName == request.name }?.recordId
        } else {
            null
        }
    if (createdGroupId != null) return queue.completeCategoryGroupCreate(request, createdGroupId)

    val createdCategoryId =
        if (request.kind == BudgetReorderKind.CREATE_CATEGORY) {
            host.categoryRecords
                .firstOrNull { record ->
                    record.displayName == request.name &&
                        record.recordBody()?.let { body ->
                            body.stringValue(GROUP_FIELD) == request.parentGroupId ||
                                body.stringValue(GROUP_ID_COLUMN) == request.parentGroupId
                        } == true
                }?.recordId
        } else {
            null
        }
    if (createdCategoryId != null) return queue.completeCategoryCreate(request, createdCategoryId)

    if (request.kind in setOf(BudgetReorderKind.CREATE_CATEGORY_GROUP, BudgetReorderKind.CREATE_CATEGORY)) {
        return queue.awaitRefresh(request, uiText(Res.string.session_queue_saved_refreshing_item))
    }
    return queue.complete(request, refreshFailed = false, message = null)
}

internal fun BudgetEditQueue.clearBudgetReorderMessage(
    budgetId: String,
    scopeId: String,
) {
    host.sessionScope.launch { updateBudgetReorderQueue { it.clearMessage(budgetId, scopeId) } }
}

internal fun BudgetEditQueue.clearBudgetReorderMessageAfterDelay(
    budgetId: String,
    scopeId: String,
    message: UiText,
) {
    host.sessionScope.launch {
        delay(FAILURE_MESSAGE_MILLIS)
        updateBudgetReorderQueue { queue ->
            if (queue.statusFor(budgetId, scopeId).message == message && !queue.waitingForConnection) {
                queue.clearMessage(budgetId, scopeId)
            } else {
                queue
            }
        }
    }
}

private const val FAILURE_MESSAGE_MILLIS = 6 * MILLIS_PER_SECOND
