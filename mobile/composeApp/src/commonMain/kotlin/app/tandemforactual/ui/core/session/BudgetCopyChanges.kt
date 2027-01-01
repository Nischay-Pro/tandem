package app.tandemforactual.ui.core.session

import androidx.compose.runtime.snapshotFlow
import app.tandemforactual.api.client.CopyEdit
import app.tandemforactual.api.client.DeviceCopyChanges
import app.tandemforactual.api.client.TandemApiException
import app.tandemforactual.api.client.budgetCopyReachedActual
import app.tandemforactual.api.client.deviceCopyChanges
import app.tandemforactual.api.client.listBudgets
import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.data.store.readPendingWrites
import app.tandemforactual.data.store.unsentWrites
import app.tandemforactual.ui.core.BUDGET_UNAVAILABLE_ERROR_CODE
import app.tandemforactual.ui.core.FILE_HAS_NEW_KEY_ERROR_CODE
import app.tandemforactual.ui.core.FILE_HAS_RESET_ERROR_CODE
import app.tandemforactual.ui.core.FILE_NEEDS_UPLOAD_ERROR_CODE
import app.tandemforactual.ui.core.OUT_OF_SYNC_ERROR_CODE
import app.tandemforactual.ui.core.QUEUED_STATUS
import app.tandemforactual.ui.core.SENDING_STATUS
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.budget.copyEdit
import app.tandemforactual.ui.core.session.budget.lostWithCopy
import app.tandemforactual.ui.core.session.budget.pendingBudgetMutationCount
import app.tandemforactual.ui.core.session.budget.pendingBudgetMutationsFor
import app.tandemforactual.ui.core.session.budget.settleConfirmed
import app.tandemforactual.ui.core.session.budget.withoutHeldRefreshes
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_sync_failed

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

/** Failures after which this copy can never upload again, unlike a lost sign-in or a server that's busy or away. */
internal val COPY_CANT_UPLOAD =
    setOf(
        FILE_HAS_RESET_ERROR_CODE,
        FILE_HAS_NEW_KEY_ERROR_CODE,
        FILE_NEEDS_UPLOAD_ERROR_CODE,
        BUDGET_UNAVAILABLE_ERROR_CODE,
        OUT_OF_SYNC_ERROR_CODE,
    )

/**
 * Sends what the device's copy of [budgetId] still holds. Returns the failure when the copy may still send it later; one
 * in [COPY_CANT_UPLOAD] leaves nothing to wait for.
 */
internal suspend fun TandemMobileSession.sendCopy(
    budgetId: String,
    password: String?,
): TandemApiException? =
    try {
        apiClient.budgetCopyReachedActual(budgetId, replayPassword(budgetId, password))
        null
    } catch (error: TandemApiException) {
        error.takeIf { it.errorCode !in COPY_CANT_UPLOAD }
    }

/** The unsent edits a fresh copy should get, held for review when the old one saved them or can't tell. */
internal suspend fun TandemMobileSession.editsToReplay(
    budgetId: String,
    password: String?,
): List<OutboxOperationEntity> {
    val local = repository ?: return emptyList()
    val unlocked = replayPassword(budgetId, password)
    // A copy with nothing left to send holds nothing Actual lacks, whatever the rows say.
    val allSent = copyOnlyChanges(budgetId, password)?.count == 0
    val lost = lostWithCopy(budgetId, unlocked)
    val writes =
        local.unsentWrites(budgetId, { !allSent && lost(it) }) {
            copyEdit(it, unlocked) != CopyEdit.NOT_SAVED
        }
    return budgetQueue.withoutHeldRefreshes(writes)
}

/**
 * Sends what the old copy holds and settles what Actual then has. False when the copy still holds a change it may send
 * later, as only this copy has it. [leaveUnsent] goes on all the same, when the server still lists budgets and so can
 * give a fresh copy.
 */
internal suspend fun TandemMobileSession.sendAndSettleCopy(
    budgetId: String,
    password: String?,
    leaveUnsent: Boolean,
): Boolean {
    stoppedDownload = null
    val failed = sendCopy(budgetId, password)
    budgetQueue.settleConfirmed(budgetId, replayPassword(budgetId, password))
    val blocking = failed?.takeIf { (copyOnlyChanges(budgetId, password)?.count ?: 0) > 0 }
    var goesOn = true
    if (blocking != null) {
        // A server that doesn't even list budgets can't give a fresh copy either, so there is nothing to offer.
        val lists = expectedResult { apiClient.listBudgets() }.isSuccess
        goesOn = leaveUnsent && lists
        if (!goesOn) {
            stoppedDownload = budgetId.takeIf { lists }
            val message = blocking.userFacingMessage(uiText(Res.string.session_sync_failed), ApiFailureContext.SYNC)
            syncPresentation = syncPresentation.failed(message)
        }
    }
    return goesOn
}

/** Keeps the copy a stopped "Download again" was about to replace. */
internal fun TandemMobileSession.forgetStoppedDownload() {
    stoppedDownload = null
}

/** The password that opens [budgetId]'s copy: the one this session unlocked it with, else [password]. */
internal fun TandemMobileSession.replayPassword(
    budgetId: String,
    password: String?,
): String? = scheduleActionEncryptionPasswords[budgetId]?.takeIf { it.isNotBlank() } ?: password?.takeIf { it.isNotBlank() }
