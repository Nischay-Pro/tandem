package app.tandemforactual.ui.core.session.conflicts

import app.tandemforactual.api.client.TandemApiException
import app.tandemforactual.api.client.budgetCopyReachedActual
import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.data.store.findWrite
import app.tandemforactual.ui.core.SIGN_IN_EXPIRED_ERROR_CODE
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.COPY_CANT_UPLOAD
import app.tandemforactual.ui.core.session.SessionHost
import app.tandemforactual.ui.core.session.budget.SAVED_IN_COPY
import app.tandemforactual.ui.core.session.budget.copyEdit
import app.tandemforactual.ui.core.session.budget.discardedWith
import app.tandemforactual.ui.core.session.budget.followCopy
import app.tandemforactual.ui.core.session.budget.restoreBudgetReorderQueue
import app.tandemforactual.ui.core.session.budget.retryQueuedBudgetReorders
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_api_invalid_device_credential
import app.tandemforactual.ui.generated.resources.session_discard_saved_cannot_upload
import app.tandemforactual.ui.generated.resources.session_discard_saved_in_actual
import app.tandemforactual.ui.generated.resources.session_discard_saved_in_budget
import app.tandemforactual.ui.generated.resources.session_discard_saved_signed_out

/**
 * Whether discarding [operation], with the changes that go with it, would drop one the device's copy saved, which still
 * goes to Actual. Not for a budget replaced in Actual, which never gets what its old copy holds.
 */
internal suspend fun SessionHost.discardTakesSavedChange(operation: OutboxOperationEntity): Boolean {
    val local = repository ?: return false
    if (operation.budgetId in replacedBudgets || !budgetQueue.restoreBudgetReorderQueue()) return false
    val others = budgetQueue.discardedWith(operation.operationId).mapNotNull { local.findWrite(it.operationId) }
    return (others + operation).distinctBy { it.operationId }.any { copyEdit(it) in SAVED_IN_COPY }
}

internal suspend fun SessionHost.keepSavedChange(budgetId: String) {
    val message = savedChangeMessage(budgetId)
    budgetQueue.followCopy(budgetId)
    budgetQueue.retryQueuedBudgetReorders()
    loadLocalRecords(budgetId)
    reportTransactionWriteMessage(message)
}

/** Sends the copy's changes, to say whether Actual has this one, will get it, or never can from this copy. */
private suspend fun SessionHost.savedChangeMessage(budgetId: String): UiText =
    try {
        if (apiClient.budgetCopyReachedActual(budgetId, scheduleActionEncryptionPasswords[budgetId])) {
            uiText(Res.string.session_discard_saved_in_actual)
        } else {
            uiText(Res.string.session_discard_saved_in_budget)
        }
    } catch (error: TandemApiException) {
        when (error.errorCode) {
            in COPY_CANT_UPLOAD -> {
                uiText(Res.string.session_discard_saved_cannot_upload)
            }

            SIGN_IN_EXPIRED_ERROR_CODE -> {
                uiText(Res.string.session_discard_saved_signed_out, uiText(Res.string.session_api_invalid_device_credential))
            }

            else -> {
                uiText(Res.string.session_discard_saved_in_budget)
            }
        }
    }
