package app.tandemforactual.ui.core.session

import app.tandemforactual.api.client.TandemApiException
import app.tandemforactual.api.client.budgetEditApplied
import app.tandemforactual.api.client.unsentBudgetChanges
import app.tandemforactual.data.database.OutboxOperationEntity

/**
 * Changes saved in the device's copy of [budgetId] that haven't reached Actual, after trying to send them when
 * [sendFirst]. Setting the copy aside keeps them only in that backup. 0 when the copy can't be opened.
 */
internal suspend fun TandemMobileSession.copyOnlyChangeCount(
    budgetId: String,
    password: String?,
    sendFirst: Boolean = false,
): Int =
    try {
        apiClient.unsentBudgetChanges(budgetId, replayPassword(budgetId, password), sendFirst)
    } catch (_: TandemApiException) {
        0
    }

/**
 * Whether the device's copy applied [operation]'s edit, so a fresh copy must not be sent it again. A copy that can't be
 * opened may hold it, so that counts too.
 */
internal suspend fun TandemMobileSession.copyMayHaveApplied(
    operation: OutboxOperationEntity,
    password: String?,
): Boolean =
    try {
        apiClient.budgetEditApplied(operation.budgetId, operation.operationId, replayPassword(operation.budgetId, password))
    } catch (_: TandemApiException) {
        true
    }

/** The password that opens [budgetId]'s copy: the one this session unlocked it with, else [password]. */
internal fun TandemMobileSession.replayPassword(
    budgetId: String,
    password: String?,
): String? = scheduleActionEncryptionPasswords[budgetId]?.takeIf { it.isNotBlank() } ?: password?.takeIf { it.isNotBlank() }
