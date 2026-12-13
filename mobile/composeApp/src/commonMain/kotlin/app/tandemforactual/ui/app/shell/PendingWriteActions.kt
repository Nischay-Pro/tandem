package app.tandemforactual.ui.app.shell

import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.conflicts.ConflictController
import app.tandemforactual.ui.core.state.AppState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** Conflict and uncertain-write actions the pending-write screens call. */
internal class PendingWriteActions(
    private val state: AppState,
    private val mobileSession: TandemMobileSession,
    private val coroutineScope: CoroutineScope,
) {
    private val encryptionPassword get() = state.encryptedPassword.takeIf { it.isNotBlank() }

    fun resolveConflict(
        operationId: String,
        keepDeviceVersion: Boolean,
        reviewedRevision: String,
    ) {
        if (!mobileSession.isSavingTransaction) {
            launchPendingWriteAction {
                resolveConflict(
                    budgetId = state.selectedBudgetId,
                    operationId = operationId,
                    keepDeviceVersion = keepDeviceVersion,
                    encryptionPassword = encryptionPassword,
                    reviewedRevision = reviewedRevision,
                )
            }
        }
    }

    fun discardWrite(operationId: String) {
        launchPendingWriteAction { discardWrite(state.selectedBudgetId, operationId, encryptionPassword) }
    }

    fun retryUncertainWrite(operationId: String) {
        launchPendingWriteAction { retryUncertainWrite(state.selectedBudgetId, operationId, encryptionPassword) }
    }

    /** Ignores another retry, discard or conflict decision while one is still running. */
    private fun launchPendingWriteAction(action: suspend ConflictController.() -> Unit) {
        val conflicts = mobileSession.conflicts
        if (conflicts.writeInFlight) return
        conflicts.writeInFlight = true
        coroutineScope
            .launch { conflicts.action() }
            .invokeOnCompletion { conflicts.writeInFlight = false }
    }

    fun checkUncertainWriteStatus(operationId: String) {
        if (!mobileSession.isSyncing) {
            coroutineScope.launch {
                mobileSession.conflicts.checkUncertainWriteStatus(state.selectedBudgetId, operationId, encryptionPassword)
            }
        }
    }
}
