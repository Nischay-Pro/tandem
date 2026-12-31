package app.tandemforactual.ui.core.session

import androidx.compose.runtime.snapshotFlow
import app.tandemforactual.api.client.DeviceCopyChanges
import app.tandemforactual.api.client.TandemApiException
import app.tandemforactual.api.client.budgetCopyReachedActual
import app.tandemforactual.api.client.budgetEditSaved
import app.tandemforactual.api.client.deviceCopyChanges
import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.data.store.beginScheduleAction
import app.tandemforactual.data.store.completeScheduleAction
import app.tandemforactual.data.store.readPendingWrites
import app.tandemforactual.data.store.unsentWrites
import app.tandemforactual.ui.core.BUDGET_MUTATION_RECORD
import app.tandemforactual.ui.core.QUEUED_STATUS
import app.tandemforactual.ui.core.SCHEDULE_ACTION_RECORD
import app.tandemforactual.ui.core.SENDING_STATUS
import app.tandemforactual.ui.core.SEND_INTERRUPTED_ERROR_CODE
import app.tandemforactual.ui.core.session.budget.pendingBudgetMutationCount
import app.tandemforactual.ui.core.session.budget.pendingBudgetMutationsFor

/** Changes saved in the device's copy of [budgetId] that haven't reached Actual, or null when it can't be read to tell. */
internal suspend fun TandemMobileSession.copyOnlyChanges(
    budgetId: String,
    password: String?,
    queued: Set<String> = emptySet(),
): DeviceCopyChanges? = expectedResult { apiClient.deviceCopyChanges(budgetId, replayPassword(budgetId, password), queued) }.getOrNull()

/** The changes of [budgetId] still waiting to be sent, in whichever store holds them. */
internal suspend fun TandemMobileSession.queuedOperations(budgetId: String): Set<String> {
    val sendable = setOf(QUEUED_STATUS, SENDING_STATUS)
    val stores = listOfNotNull(mainStorage, budgetStorage).map { it.repository }.distinct()
    val writes = stores.flatMap { it.readPendingWrites(budgetId) }.filter { it.status in sendable }
    val moves = budgetQueue.pendingBudgetMutationsFor(budgetId)
    return writes.mapTo(mutableSetOf()) { it.operationId } + moves.map { it.operationId }
}

/** Reads again what only the copy of [budgetId] holds; an earlier count stays when the copy can't be read. */
internal suspend fun TandemMobileSession.refreshUnsentInCopy(budgetId: String) {
    // Once more at once: a download or switch may have replaced the copy under the first read.
    val changes = readCopyChanges(budgetId) ?: readCopyChanges(budgetId)
    if (changes == null) {
        unreadableCopies = unreadableCopies + budgetId
        return
    }
    unreadableCopies = unreadableCopies - budgetId
    unsentInCopy = unsentInCopy + (budgetId to changes.count)
    notInCopy = notInCopy + (budgetId to changes.notApplied)
}

private suspend fun TandemMobileSession.readCopyChanges(budgetId: String): DeviceCopyChanges? {
    val queued = expectedResult { queuedOperations(budgetId) }.getOrNull() ?: return null
    return copyOnlyChanges(budgetId, password = null, queued)
}

/** What only the copy holds changes with a sync, or with an edit that reached it. */
internal suspend fun TandemMobileSession.observeUnsentInCopy(budgetId: String) {
    snapshotFlow { listOf(isSyncing, localSyncState, pendingWrites, budgetQueue.pendingBudgetMutationCount(budgetId)) }
        .collect { refreshUnsentInCopy(budgetId) }
}

/** Sends what the device's copy of [budgetId] still holds; whether Actual then has all of it, false when that's unknown. */
internal suspend fun TandemMobileSession.copyReachedActual(
    budgetId: String,
    password: String?,
): Boolean =
    try {
        apiClient.budgetCopyReachedActual(budgetId, replayPassword(budgetId, password))
    } catch (_: TandemApiException) {
        false
    }

/**
 * Whether the device's copy of [budgetId] applied the edit [operationId], or null when it can't be opened to tell, or
 * doesn't have it but was downloaded after [sentAt].
 */
internal suspend fun TandemMobileSession.copyApplied(
    budgetId: String,
    operationId: String,
    password: String?,
    sentAt: Long = Long.MAX_VALUE,
): Boolean? =
    try {
        apiClient.budgetEditSaved(budgetId, operationId, replayPassword(budgetId, password), sentAt)
    } catch (_: TandemApiException) {
        null
    }

/**
 * The unsent edits a fresh copy should get, held for review when the old one applied them or can't tell. Once everything
 * in the old copy is [inActual], a schedule change it applied is finished, so it's completed instead.
 */
internal suspend fun TandemMobileSession.editsToReplay(
    budgetId: String,
    password: String?,
    inActual: Boolean,
): List<OutboxOperationEntity> {
    val local = repository ?: return emptyList()
    val finished = mutableSetOf<String>()
    val writes =
        local.unsentWrites(budgetId) { write ->
            val cutOff = write.recordType == BUDGET_MUTATION_RECORD && write.lastErrorCode == SEND_INTERRUPTED_ERROR_CODE
            val sentAt = if (cutOff) write.updatedAtEpochMs else Long.MAX_VALUE
            val applied = copyApplied(budgetId, write.operationId, password, sentAt)
            if (inActual && applied == true && write.recordType == SCHEDULE_ACTION_RECORD) finished += write.operationId
            applied != false
        }
    finished.forEach { id -> if (local.beginScheduleAction(id)) local.completeScheduleAction(id) }
    return writes.filterNot { it.operationId in finished }
}

/** The password that opens [budgetId]'s copy: the one this session unlocked it with, else [password]. */
internal fun TandemMobileSession.replayPassword(
    budgetId: String,
    password: String?,
): String? = scheduleActionEncryptionPasswords[budgetId]?.takeIf { it.isNotBlank() } ?: password?.takeIf { it.isNotBlank() }
