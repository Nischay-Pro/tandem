package app.tandemforactual.ui.core.session.budget

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import app.tandemforactual.data.store.AppPreferencesStore
import app.tandemforactual.data.store.LocalBudgetMutationQueueSnapshot
import app.tandemforactual.data.store.createdRecordIds
import app.tandemforactual.data.store.recoverInterruptedBudgetMutations
import app.tandemforactual.ui.core.CONFLICT_STATUS
import app.tandemforactual.ui.core.UNCERTAIN_STATUS
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.BUDGET_QUEUE_RESTORE_ERROR
import app.tandemforactual.ui.core.session.BudgetReorderQueueState
import app.tandemforactual.ui.core.session.answeredBy
import app.tandemforactual.ui.core.session.budget.BudgetEditQueue
import app.tandemforactual.ui.core.session.decodeBudgetReorderQueue
import app.tandemforactual.ui.core.session.enqueue
import app.tandemforactual.ui.core.session.expectedResult
import app.tandemforactual.ui.core.session.localStorageFailureMessage
import app.tandemforactual.ui.core.session.recoverExpected
import app.tandemforactual.ui.core.session.save
import app.tandemforactual.ui.core.session.storageSwappedSinceAsked
import app.tandemforactual.ui.core.session.unlessSending
import app.tandemforactual.ui.core.session.withCreatedIds
import app.tandemforactual.ui.core.session.withoutBudget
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
        // Again when other storage is opened meanwhile: the queue it holds is another one.
        while (!budgetQueueLoaded) {
            if (host.budgetMutationQueuePersistence == null) {
                budgetQueueLoaded = true
                break
            }
            val repository = host.repository
            val read =
                recoverExpected({
                    // Runs for each storage bound, so a `sending` row no send holds was left behind.
                    val idle = sendMutex.unlessSending { repository?.recoverInterruptedBudgetMutations { editSavedOnDevice(it) } }
                    // A send held the lock, so what was left behind is recovered once it's over.
                    if (!idle) host.sessionScope.launch { expectedResult { recoverUnownedSends() } }
                    // Storage opened meanwhile is recovered before it's read.
                    budgetQueuePersistenceMutex.withLock { if (host.repository === repository) loadStoredQueue() }
                    if (host.budgetActionMessage == BUDGET_QUEUE_RESTORE_ERROR) host.feedback.clearBudgetActionMessage()
                    true
                }) { offerRestoreRetry() }
            if (!read) return@withLock false
        }
        true
    }

private suspend fun BudgetEditQueue.loadStoredQueue() {
    val persistence = host.budgetMutationQueuePersistence ?: return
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
        persistence.save(restoredState, host.nowEpochMillis())
        host.preferencesStore?.putValue(AppPreferencesStore.PENDING_BUDGET_REORDERS_KEY, "")
    }
    val choices = storedChoices()
    // What was read belongs to [persistence] alone, so it isn't shown as the queue of storage opened meanwhile.
    if (host.budgetMutationQueuePersistence !== persistence) return
    budgetReorderQueueState = restoredState.copy(awaitingChoice = choices)
    budgetQueueLoaded = true
}

internal fun LocalBudgetMutationQueueSnapshot.toQueueState(): BudgetReorderQueueState {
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

internal suspend fun BudgetEditQueue.dropQueuedChanges(budgetId: String) {
    // Read first: a read that came after would bring them back.
    restoreBudgetReorderQueue()
    if (budgetReorderQueue.moves.any { it.budgetId == budgetId }) updateBudgetReorderQueue { it.withoutBudget(budgetId) }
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

/**
 * Saves [state] in the storage whose queue is loaded and shows it. False when other storage was opened first: its queue
 * isn't read yet and stays as it is. Callers hold [BudgetEditQueue.budgetQueuePersistenceMutex].
 */
internal suspend fun BudgetEditQueue.persistBudgetReorderQueueNow(
    state: BudgetReorderQueueState,
    supersededOperationIds: Set<String> = emptySet(),
): Boolean {
    val persistence = host.budgetMutationQueuePersistence
    val loaded = persistence == null || budgetQueueLoaded
    if (loaded) {
        persistence?.let {
            it.save(state, host.nowEpochMillis(), supersededOperationIds)
            runCatching { host.preferencesStore?.putValue(AppPreferencesStore.PENDING_BUDGET_REORDERS_KEY, "") }
        }
        // Storage opened during the write has its own queue, which this one must not be shown as.
        if (persistence == null || budgetQueueLoaded) budgetReorderQueueState = state
    }
    return loaded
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
        if (host.storageSwappedSinceAsked()) {
            host.feedback.budgetActionMessage = uiText(Res.string.session_change_save_failed)
            return@withLock false
        }
        persistOutsideOpenStorage(transform)?.let { return@withLock it }
        val created = host.repository?.createdRecordIds().orEmpty()
        val transformed =
            transform(budgetReorderQueueState)
                .withEditTimes(budgetReorderQueueState, host.nowEpochMillis())
                .withCreatedIds(created, budgetReorderQueueState.moves)
        val edited = withoutNeedlessUndos(transformed)
        val answered = edited.answeredBy(transformed.moves - budgetReorderQueueState.moves.toSet()).map { it.operationId }
        val next = answered.fold(edited) { queue, operationId -> queue.withoutChoice(operationId) }
        val saved =
            recoverExpected({ persistBudgetReorderQueueNow(next, answered.toSet()) }) { error ->
                host.feedback.setBudgetActionMessage(
                    text = localStorageFailureMessage(error, uiText(Res.string.session_change_save_failed)),
                    actionLabel = uiText(Res.string.sync_try_again),
                    retryAction = { persistBudgetReorderQueueMutation(transform) },
                )
                false
            }
        if (saved) host.feedback.budgetActionMessage = null
        saved.takeIf { it || budgetQueueLoaded }
        // Null when other storage was opened first: the edit joins its queue once that is read.
    } ?: persistMutationOnceRestored(transform)
}
