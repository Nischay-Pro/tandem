package app.tandemforactual.ui.core.session.budget

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import app.tandemforactual.api.client.TandemApiException
import app.tandemforactual.api.client.budgetEditApplied
import app.tandemforactual.data.actual.CHANGED_ON_ANOTHER_DEVICE
import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.data.store.AppPreferencesStore
import app.tandemforactual.data.store.LocalBudgetMutationOutboxItem
import app.tandemforactual.data.store.LocalBudgetMutationQueueSnapshot
import app.tandemforactual.data.store.budgetMutationsRejectedWith
import app.tandemforactual.data.store.recoverInterruptedBudgetMutations
import app.tandemforactual.ui.core.CONFLICT_STATUS
import app.tandemforactual.ui.core.UNCERTAIN_STATUS
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.BUDGET_QUEUE_RESTORE_ERROR
import app.tandemforactual.ui.core.session.BudgetMutationQueuePersistence
import app.tandemforactual.ui.core.session.BudgetReorderQueueState
import app.tandemforactual.ui.core.session.QueuedBudgetReorder
import app.tandemforactual.ui.core.session.answeredBy
import app.tandemforactual.ui.core.session.budget.BudgetEditQueue
import app.tandemforactual.ui.core.session.decodeBudgetReorderQueue
import app.tandemforactual.ui.core.session.encodeBudgetReorderQueue
import app.tandemforactual.ui.core.session.encodeBudgetReorderQueueMetadata
import app.tandemforactual.ui.core.session.enqueue
import app.tandemforactual.ui.core.session.localStorageFailureMessage
import app.tandemforactual.ui.core.session.recoverExpected
import app.tandemforactual.ui.core.session.withoutChoice
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_category_change_saving
import app.tandemforactual.ui.generated.resources.session_change_save_failed
import app.tandemforactual.ui.generated.resources.session_change_storage_unavailable
import app.tandemforactual.ui.generated.resources.sync_try_again
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock

internal suspend fun BudgetEditQueue.restoreBudgetReorderQueue(): Boolean =
    budgetQueueRestoreMutex.withLock {
        if (budgetQueueLoaded) return@withLock true
        val persistence = host.budgetMutationQueuePersistence
        if (persistence == null) {
            budgetQueueLoaded = true
            return@withLock true
        }
        recoverExpected({
            // Runs once per session, before this queue sends anything, so any `sending` row
            // left behind belongs to a request from an earlier process.
            host.repository?.recoverInterruptedBudgetMutations { appliedOnDevice(it) }
            budgetQueuePersistenceMutex.withLock { loadStoredQueue(persistence) }
            if (host.budgetActionMessage == BUDGET_QUEUE_RESTORE_ERROR) host.feedback.clearBudgetActionMessage()
            true
        }) { offerRestoreRetry() }
    }

/** Whether the device's copy saved [operation]'s edit before Tandem closed, so resending it changes nothing. */
internal suspend fun BudgetEditQueue.appliedOnDevice(operation: OutboxOperationEntity): Boolean =
    try {
        host.apiClient.budgetEditApplied(
            operation.budgetId,
            operation.operationId,
            host.scheduleActionEncryptionPasswords[operation.budgetId],
        )
    } catch (_: TandemApiException) {
        false
    }

private suspend fun BudgetEditQueue.loadStoredQueue(persistence: BudgetMutationQueuePersistence) {
    val pendingBeforeRestore = budgetReorderQueueState.moves
    val restoredFromRoom = persistence.read()
    val hasStoredRoomQueue = restoredFromRoom.items.isNotEmpty() || restoredFromRoom.metadataJson != null
    val restored =
        if (hasStoredRoomQueue) {
            restoredFromRoom.toQueueState()
        } else {
            decodeBudgetReorderQueue(host.preferencesStore?.read()?.get(AppPreferencesStore.PENDING_BUDGET_REORDERS_KEY))
        }
    val restoredState =
        pendingBeforeRestore.fold(restored) { current, move ->
            if (move in current.moves) current else current.enqueue(move)
        }
    val hasUnpersistedMoves =
        restoredState.moves.any { move ->
            restoredFromRoom.items.none { it.operationId == move.operationId }
        }
    if (hasUnpersistedMoves || (!hasStoredRoomQueue && restoredState.moves.isNotEmpty())) {
        persistBudgetReorderQueueNow(restoredState)
        host.preferencesStore?.putValue(AppPreferencesStore.PENDING_BUDGET_REORDERS_KEY, "")
    }
    budgetReorderQueueState = restoredState.copy(awaitingChoice = storedChoices())
    budgetQueueLoaded = true
}

private suspend fun BudgetEditQueue.storedChoices(): List<QueuedBudgetReorder> =
    host.repository
        ?.budgetMutationsRejectedWith(CHANGED_ON_ANOTHER_DEVICE)
        .orEmpty()
        .mapNotNull { it.queuedMove() }

private fun LocalBudgetMutationQueueSnapshot.toQueueState(): BudgetReorderQueueState {
    val metadata = decodeBudgetReorderQueue(metadataJson)
    val moves = queuedMoves().map { it ?: error("A saved budget change could not be read.") }
    return moves.fold(BudgetReorderQueueState()) { current, move -> current.enqueue(move) }.copy(
        categoryGroupIdAliases = metadata.categoryGroupIdAliases,
        categoryIdAliases = metadata.categoryIdAliases,
        waitingForConnection =
            moves.isNotEmpty() &&
                (
                    metadata.waitingForConnection ||
                        items.any { it.status in setOf(UNCERTAIN_STATUS, CONFLICT_STATUS) }
                ),
    )
}

private fun BudgetEditQueue.offerRestoreRetry(): Boolean {
    host.feedback.setBudgetActionMessage(
        text = BUDGET_QUEUE_RESTORE_ERROR,
        actionLabel = uiText(Res.string.sync_try_again),
        retryAction = {
            val restored = restoreBudgetReorderQueue()
            if (restored) host.feedback.clearBudgetActionMessage()
            restored
        },
    )
    return false
}

internal suspend fun BudgetEditQueue.updateBudgetReorderQueue(transform: (BudgetReorderQueueState) -> BudgetReorderQueueState) {
    budgetQueuePersistenceMutex.withLock { budgetReorderQueueState = transform(budgetReorderQueueState) }
    persistBudgetReorderQueue()
}

internal fun BudgetEditQueue.persistBudgetReorderQueue() {
    if (host.isSigningOut) return
    if (!budgetQueueLoaded) return
    if (host.budgetMutationQueuePersistence == null) return
    host.sessionScope.launch { saveBudgetReorderQueueOrOfferRetry() }
}

internal suspend fun BudgetEditQueue.persistCurrentBudgetReorderQueue(supersededOperationIds: Set<String> = emptySet()) {
    budgetQueuePersistenceMutex.withLock {
        if (budgetQueueLoaded) persistBudgetReorderQueueNow(budgetReorderQueueState, supersededOperationIds)
    }
}

internal suspend fun BudgetEditQueue.persistBudgetReorderQueueNow(
    state: BudgetReorderQueueState,
    supersededOperationIds: Set<String> = emptySet(),
) {
    val persistence = host.budgetMutationQueuePersistence ?: return
    val persistedAt = host.nowEpochMillis()
    val items =
        state.moves.mapIndexed { index, move ->
            LocalBudgetMutationOutboxItem(
                operationId = move.operationId,
                budgetId = move.budgetId,
                action = move.kind.name,
                recordId = move.itemId,
                patchJson = encodeBudgetReorderQueue(BudgetReorderQueueState().enqueue(move)),
                createdAtEpochMs = persistedAt + index,
            )
        }
    persistence.replace(items, encodeBudgetReorderQueueMetadata(state), supersededOperationIds)
    runCatching { host.preferencesStore?.putValue(AppPreferencesStore.PENDING_BUDGET_REORDERS_KEY, "") }
}

internal suspend fun BudgetEditQueue.persistBudgetReorderQueueMutation(
    transform: (BudgetReorderQueueState) -> BudgetReorderQueueState,
): Boolean {
    if (isPersistingBudgetMutation) {
        host.feedback.budgetActionMessage = uiText(Res.string.session_category_change_saving)
        return false
    }
    isPersistingBudgetMutation = true
    return try {
        persistMutationOnceRestored(transform)
    } finally {
        isPersistingBudgetMutation = false
    }
}

private suspend fun BudgetEditQueue.persistMutationOnceRestored(transform: (BudgetReorderQueueState) -> BudgetReorderQueueState): Boolean {
    if (!restoreBudgetReorderQueue()) return false
    if (host.budgetMutationQueuePersistence == null) {
        host.feedback.budgetActionMessage = uiText(Res.string.session_change_storage_unavailable)
        return false
    }
    return budgetQueuePersistenceMutex.withLock {
        val edited = transform(budgetReorderQueueState).withEditTimes(budgetReorderQueueState, host.nowEpochMillis())
        val answered = edited.answeredBy(edited.moves - budgetReorderQueueState.moves.toSet()).map { it.operationId }
        val next = answered.fold(edited) { queue, operationId -> queue.withoutChoice(operationId) }
        val saved =
            recoverExpected({
                persistBudgetReorderQueueNow(next, answered.toSet())
                true
            }) { error ->
                host.feedback.setBudgetActionMessage(
                    text = localStorageFailureMessage(error, uiText(Res.string.session_change_save_failed)),
                    actionLabel = uiText(Res.string.sync_try_again),
                    retryAction = { persistBudgetReorderQueueMutation(transform) },
                )
                false
            }
        if (saved) {
            budgetReorderQueueState = next
            host.feedback.budgetActionMessage = null
        }
        saved
    }
}
