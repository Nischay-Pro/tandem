package app.tandemforactual.ui.core.session

import app.tandemforactual.api.client.TandemApiException
import app.tandemforactual.api.client.budgetCopyReachedActual
import app.tandemforactual.api.client.budgetEditApplied
import app.tandemforactual.api.client.unsentBudgetChanges
import app.tandemforactual.api.client.unsentChangesAreExact
import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.data.store.beginScheduleAction
import app.tandemforactual.data.store.completeScheduleAction
import app.tandemforactual.data.store.unsentWrites
import app.tandemforactual.ui.core.SCHEDULE_ACTION_RECORD

/**
 * Changes saved in the device's copy of [budgetId] that haven't reached Actual. Setting the copy aside keeps them only
 * in that backup. None when the copy can't be opened.
 */
internal suspend fun TandemMobileSession.copyOnlyChanges(
    budgetId: String,
    password: String?,
): CopyOnlyChanges =
    try {
        val key = replayPassword(budgetId, password)
        CopyOnlyChanges(apiClient.unsentBudgetChanges(budgetId, key), apiClient.unsentChangesAreExact(budgetId, key))
    } catch (_: TandemApiException) {
        CopyOnlyChanges(count = 0, exact = true)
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

/** Whether the device's copy of [budgetId] applied the edit [operationId], or null when it can't be opened to tell. */
internal suspend fun TandemMobileSession.copyApplied(
    budgetId: String,
    operationId: String,
    password: String?,
): Boolean? =
    try {
        apiClient.budgetEditApplied(budgetId, operationId, replayPassword(budgetId, password))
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
            val applied = copyApplied(budgetId, write.operationId, password)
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
