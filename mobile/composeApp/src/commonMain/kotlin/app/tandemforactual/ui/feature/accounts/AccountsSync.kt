package app.tandemforactual.ui.feature.accounts

import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

internal fun canPullToSync(
    state: AppState,
    mobileSession: TandemMobileSession,
): Boolean = state.selectedBudgetId.isNotBlank() && mobileSession.isAuthenticated && !state.readOnlyMode

internal fun syncBudget(
    state: AppState,
    mobileSession: TandemMobileSession,
    scope: CoroutineScope,
) {
    if (mobileSession.isSyncing || state.selectedBudgetId.isBlank()) return
    scope.launch { mobileSession.synchronize(state.selectedBudgetId, state.encryptedPassword.takeIf { it.isNotBlank() }) }
}

internal fun bankSyncAction(
    state: AppState,
    mobileSession: TandemMobileSession,
    scope: CoroutineScope,
    isRefreshing: Boolean,
): () -> Unit =
    {
        val canSync = mobileSession.isAuthenticated && !state.readOnlyMode && state.selectedBudgetId.isNotBlank()
        if (!isRefreshing && canSync) {
            scope.launch {
                mobileSession.banking.runBankSync(
                    state.selectedBudgetId,
                    state.encryptedPassword.takeIf { it.isNotBlank() },
                )
            }
        }
    }
