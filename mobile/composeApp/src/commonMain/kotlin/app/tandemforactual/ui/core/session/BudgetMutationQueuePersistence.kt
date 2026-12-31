package app.tandemforactual.ui.core.session

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import app.tandemforactual.data.store.LocalBudgetMutationOutboxItem
import app.tandemforactual.data.store.LocalBudgetMutationQueueSnapshot
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.readBudgetMutationQueue
import app.tandemforactual.data.store.replaceBudgetMutationQueue

internal interface BudgetMutationQueuePersistence {
    suspend fun read(): LocalBudgetMutationQueueSnapshot

    suspend fun replace(
        items: List<LocalBudgetMutationOutboxItem>,
        metadataJson: String,
        supersededOperationIds: Set<String> = emptySet(),
    )
}

internal class LocalBudgetRepositoryMutationQueuePersistence(
    internal val repository: LocalBudgetRepository,
) : BudgetMutationQueuePersistence {
    override suspend fun read(): LocalBudgetMutationQueueSnapshot = repository.readBudgetMutationQueue()

    override suspend fun replace(
        items: List<LocalBudgetMutationOutboxItem>,
        metadataJson: String,
        supersededOperationIds: Set<String>,
    ) = repository.replaceBudgetMutationQueue(items, metadataJson, supersededOperationIds)
}

/** The open vault for its own budget, and main storage for every budget that isn't a locked encrypted one. */
internal fun TandemMobileSession.queueStorageOf(budgetId: String): BudgetMutationQueuePersistence? =
    when {
        boundEncryptedBudgetId == budgetId -> budgetMutationQueuePersistence
        vaultLocked(budgetId) -> null
        else -> queuePersistenceOverride ?: mainStorage?.queuePersistence
    }

/** Replaces the stored queue with [state], saved at [savedAtEpochMs]. */
internal suspend fun BudgetMutationQueuePersistence.save(
    state: BudgetReorderQueueState,
    savedAtEpochMs: Long,
    supersededOperationIds: Set<String> = emptySet(),
) {
    val items =
        state.moves.mapIndexed { index, move ->
            LocalBudgetMutationOutboxItem(
                operationId = move.operationId,
                budgetId = move.budgetId,
                action = move.kind.name,
                recordId = move.itemId,
                patchJson = encodeBudgetReorderQueue(BudgetReorderQueueState().enqueue(move)),
                createdAtEpochMs = savedAtEpochMs + index,
            )
        }
    replace(items, encodeBudgetReorderQueueMetadata(state), supersededOperationIds)
}
