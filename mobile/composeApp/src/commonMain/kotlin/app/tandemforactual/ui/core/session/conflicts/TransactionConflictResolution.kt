package app.tandemforactual.ui.core.session.conflicts
import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.data.store.BudgetSyncSummary
import app.tandemforactual.data.store.InvalidLocalWriteException
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.LocalWriteAction
import app.tandemforactual.data.store.LocalWriteRequest
import app.tandemforactual.data.store.discardWrite
import app.tandemforactual.data.store.enqueueWrite
import app.tandemforactual.data.store.findRecord
import app.tandemforactual.data.store.findWrite
import app.tandemforactual.data.store.readPendingWrites
import app.tandemforactual.ui.core.COMMITTED_STATUS
import app.tandemforactual.ui.core.CONFLICT_STATUS
import app.tandemforactual.ui.core.DELETED_RECORD_REVISION
import app.tandemforactual.ui.core.EMPTY_JSON_OBJECT
import app.tandemforactual.ui.core.QUEUED_STATUS
import app.tandemforactual.ui.core.REJECTED_STATUS
import app.tandemforactual.ui.core.SENDING_STATUS
import app.tandemforactual.ui.core.SPLIT_CHILD_FIELD_NOT_EDITABLE_ERROR_CODE
import app.tandemforactual.ui.core.UNCERTAIN_STATUS
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.recoverExpected
import app.tandemforactual.ui.core.session.toProjection
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_conflict_another_difference
import app.tandemforactual.ui.generated.resources.session_conflict_changed_again
import app.tandemforactual.ui.generated.resources.session_conflict_check_status
import app.tandemforactual.ui.generated.resources.session_conflict_confirmed_deletion
import app.tandemforactual.ui.generated.resources.session_conflict_confirmed_edit
import app.tandemforactual.ui.generated.resources.session_conflict_confirmed_no_review
import app.tandemforactual.ui.generated.resources.session_conflict_deleted
import app.tandemforactual.ui.generated.resources.session_conflict_edit_unreadable
import app.tandemforactual.ui.generated.resources.session_conflict_kept_actual
import app.tandemforactual.ui.generated.resources.session_conflict_kept_previous
import app.tandemforactual.ui.generated.resources.session_conflict_latest_unreadable
import app.tandemforactual.ui.generated.resources.session_conflict_no_latest
import app.tandemforactual.ui.generated.resources.session_conflict_no_longer_needs_review_check
import app.tandemforactual.ui.generated.resources.session_conflict_save_failed
import app.tandemforactual.ui.generated.resources.session_conflict_split_child
import app.tandemforactual.ui.generated.resources.session_conflict_unconfirmed
import kotlin.uuid.Uuid
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject

internal interface ConflictResolutionStore {
    suspend fun readPendingWrites(budgetId: String): List<OutboxOperationEntity>

    suspend fun findRecord(
        budgetId: String,
        recordType: String,
        recordId: String,
    ): BudgetRecordEntity?

    suspend fun discardWrite(operationId: String)

    suspend fun enqueueWrite(request: LocalWriteRequest)

    suspend fun findWrite(operationId: String): OutboxOperationEntity?
}

internal class RepositoryConflictResolutionStore(
    private val repository: LocalBudgetRepository,
) : ConflictResolutionStore {
    override suspend fun readPendingWrites(budgetId: String): List<OutboxOperationEntity> = repository.readPendingWrites(budgetId)

    override suspend fun findRecord(
        budgetId: String,
        recordType: String,
        recordId: String,
    ): BudgetRecordEntity? = repository.findRecord(budgetId, recordType, recordId)

    override suspend fun discardWrite(operationId: String) {
        repository.discardWrite(operationId)
    }

    override suspend fun enqueueWrite(request: LocalWriteRequest) {
        repository.enqueueWrite(request)
    }

    override suspend fun findWrite(operationId: String): OutboxOperationEntity? = repository.findWrite(operationId)
}

internal interface ConflictResolutionSync {
    suspend fun confirmConflictWithServer(
        budgetId: String,
        operationId: String,
        encryptionPassword: String?,
    ): Boolean

    suspend fun synchronize(
        budgetId: String,
        encryptionPassword: String?,
        retryQueuedBudgetMutations: Boolean,
    ): BudgetSyncSummary?
}

internal data class ConflictResolutionOutcome(
    val message: UiText,
    val saved: Boolean,
)

internal class TransactionConflictResolution(
    private val store: ConflictResolutionStore,
    private val sync: ConflictResolutionSync,
    private val nowEpochMillis: () -> Long,
    private val newOperationId: () -> String = { Uuid.random().toString() },
) {
    suspend fun resolve(
        budgetId: String,
        operationId: String,
        keepDeviceVersion: Boolean,
        encryptionPassword: String?,
        reviewedRevision: String,
    ): UiText = resolveOutcome(budgetId, operationId, keepDeviceVersion, encryptionPassword, reviewedRevision).message

    suspend fun resolveOutcome(
        budgetId: String,
        operationId: String,
        keepDeviceVersion: Boolean,
        encryptionPassword: String?,
        reviewedRevision: String,
    ): ConflictResolutionOutcome =
        recoverExpected(
            {
                run {
                    when (val review = reviewConflict(budgetId, operationId, encryptionPassword, reviewedRevision)) {
                        is ConflictReview.Settled -> {
                            ConflictResolutionOutcome(review.message, saved = false)
                        }

                        is ConflictReview.Reviewed -> {
                            if (keepDeviceVersion) {
                                keepDeviceVersion(budgetId, operationId, encryptionPassword, review)
                            } else {
                                store.discardWrite(operationId)
                                ConflictResolutionOutcome(uiText(Res.string.session_conflict_kept_actual), saved = true)
                            }
                        }
                    }
                }
            },
            { error ->
                val message =
                    if (error is InvalidLocalWriteException) invalidWriteMessage(error) else uiText(Res.string.session_conflict_unconfirmed)
                ConflictResolutionOutcome(message, saved = false)
            },
        )

    private suspend fun reviewConflict(
        budgetId: String,
        operationId: String,
        encryptionPassword: String?,
        reviewedRevision: String,
    ): ConflictReview {
        val waiting = store.readPendingWrites(budgetId).isConflict(operationId)
        val confirmed = waiting && sync.confirmConflictWithServer(budgetId, operationId, encryptionPassword)
        val confirmedOperation =
            if (confirmed) {
                store.readPendingWrites(budgetId).firstOrNull { it.operationId == operationId }?.takeIf { it.status == CONFLICT_STATUS }
            } else {
                null
            }
        val current = confirmedOperation?.let { store.findRecord(budgetId, it.recordType, it.recordId) }
        val revision = current?.let(::conflictReviewRevision)
        return when {
            !waiting -> ConflictReview.Settled(uiText(Res.string.session_conflict_no_longer_needs_review_check))
            !confirmed -> ConflictReview.Settled(uiText(Res.string.session_conflict_unconfirmed))
            confirmedOperation == null -> ConflictReview.Settled(uiText(Res.string.session_conflict_confirmed_no_review))
            current == null || revision == null || revision != reviewedRevision -> ConflictReview.Settled(changedAgain())
            revision.isBlank() -> ConflictReview.Settled(changedAgain())
            else -> ConflictReview.Reviewed(confirmedOperation, current, revision)
        }
    }

    private suspend fun keepDeviceVersion(
        budgetId: String,
        operationId: String,
        encryptionPassword: String?,
        review: ConflictReview.Reviewed,
    ): ConflictResolutionOutcome {
        val (operation, current, revision) = review
        val baseJson = current.remoteJson
        val base = baseJson?.let { runCatching { Json.parseToJsonElement(it).jsonObject }.getOrNull() }
        val patch = runCatching { Json.parseToJsonElement(operation.patchJson).jsonObject }.getOrNull()
        return when {
            current.remoteDeleted && operation.action == LocalWriteAction.DELETE.name -> {
                store.discardWrite(operationId)
                ConflictResolutionOutcome(uiText(Res.string.session_conflict_deleted), saved = true)
            }

            current.remoteDeleted || baseJson == null -> {
                ConflictResolutionOutcome(uiText(Res.string.session_conflict_no_latest), saved = false)
            }

            base == null -> {
                ConflictResolutionOutcome(uiText(Res.string.session_conflict_latest_unreadable), saved = false)
            }

            operation.action == LocalWriteAction.UPDATE.name && patch == null -> {
                ConflictResolutionOutcome(uiText(Res.string.session_conflict_edit_unreadable), saved = false)
            }

            else -> {
                val replacementId = newOperationId()
                val action = replacementAction(operation)
                val rebased = patch?.let { JsonObject(base + it) }
                store.enqueueWrite(
                    replacementWriteRequest(replacementId, budgetId, operationId, operation, action, revision, baseJson, patch, rebased),
                )
                val summary = sync.synchronize(budgetId, encryptionPassword, retryQueuedBudgetMutations = false)
                conflictResolutionOutcome(store.findWrite(replacementId), action, summary)
            }
        }
    }

    private fun changedAgain(): UiText = uiText(Res.string.session_conflict_changed_again)

    private fun invalidWriteMessage(error: InvalidLocalWriteException): UiText =
        if (error.message?.contains("cached transaction has changed", ignoreCase = true) == true) {
            changedAgain()
        } else {
            uiText(Res.string.session_conflict_save_failed)
        }

    private fun replacementAction(confirmedOperation: OutboxOperationEntity): LocalWriteAction =
        if (confirmedOperation.action == LocalWriteAction.DELETE.name) {
            LocalWriteAction.DELETE
        } else {
            LocalWriteAction.UPDATE
        }

    private fun replacementWriteRequest(
        replacementId: String,
        budgetId: String,
        operationId: String,
        confirmedOperation: OutboxOperationEntity,
        action: LocalWriteAction,
        revision: String,
        baseJson: String,
        patch: JsonObject?,
        rebased: JsonObject?,
    ): LocalWriteRequest =
        LocalWriteRequest(
            operationId = replacementId,
            idempotencyKey = replacementId,
            budgetId = budgetId,
            recordType = confirmedOperation.recordType,
            recordId = confirmedOperation.recordId,
            action = action,
            baseRevision = revision,
            baseSnapshotJson = baseJson,
            patchJson = if (action == LocalWriteAction.DELETE) EMPTY_JSON_OBJECT else checkNotNull(patch).toString(),
            optimisticJson = rebased?.toString(),
            createdAtEpochMs = nowEpochMillis(),
            optimisticProjection = rebased?.toProjection(),
            supersedesConflictOperationId = operationId,
        )

    private fun conflictResolutionOutcome(
        resolvedWrite: OutboxOperationEntity?,
        action: LocalWriteAction,
        summary: BudgetSyncSummary?,
    ): ConflictResolutionOutcome =
        when (resolvedWrite?.status) {
            COMMITTED_STATUS -> {
                val message =
                    if (action == LocalWriteAction.DELETE) {
                        uiText(Res.string.session_conflict_confirmed_deletion)
                    } else {
                        uiText(Res.string.session_conflict_confirmed_edit)
                    }
                ConflictResolutionOutcome(message, saved = true)
            }

            QUEUED_STATUS -> {
                ConflictResolutionOutcome(uiText(Res.string.session_conflict_unconfirmed), saved = false)
            }

            CONFLICT_STATUS -> {
                ConflictResolutionOutcome(uiText(Res.string.session_conflict_another_difference), saved = false)
            }

            UNCERTAIN_STATUS, SENDING_STATUS -> {
                ConflictResolutionOutcome(uiText(Res.string.session_conflict_check_status), saved = false)
            }

            REJECTED_STATUS -> {
                val message =
                    if (resolvedWrite.lastErrorCode == SPLIT_CHILD_FIELD_NOT_EDITABLE_ERROR_CODE) {
                        uiText(Res.string.session_conflict_split_child)
                    } else {
                        uiText(Res.string.session_conflict_kept_previous)
                    }
                ConflictResolutionOutcome(message, saved = false)
            }

            else -> {
                val message =
                    if (summary == null) {
                        uiText(Res.string.session_conflict_unconfirmed)
                    } else {
                        uiText(Res.string.session_conflict_unconfirmed)
                    }
                ConflictResolutionOutcome(message, saved = false)
            }
        }
}

private sealed interface ConflictReview {
    data class Settled(
        val message: UiText,
    ) : ConflictReview

    data class Reviewed(
        val operation: OutboxOperationEntity,
        val current: BudgetRecordEntity,
        val revision: String,
    ) : ConflictReview
}

private fun List<OutboxOperationEntity>.isConflict(operationId: String): Boolean =
    firstOrNull { it.operationId == operationId }?.status == CONFLICT_STATUS

internal fun conflictReviewRevision(record: BudgetRecordEntity): String? =
    record.remoteRevision ?: DELETED_RECORD_REVISION.takeIf { record.remoteDeleted }
