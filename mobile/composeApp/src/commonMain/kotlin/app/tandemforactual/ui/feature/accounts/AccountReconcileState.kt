package app.tandemforactual.ui.feature.accounts

import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.autoSaver
import androidx.compose.runtime.setValue
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveAccountSummary
import app.tandemforactual.ui.core.state.rememberAcrossPanes

/** Visibility and the cleared ticks the user changed in the reconcile dialog. */
internal class AccountReconcileState(
    showDialog: MutableState<Boolean>,
    clearedChoices: MutableState<Map<String, Boolean>>,
    statementBalance: MutableState<String>,
) {
    var showDialog by showDialog
    var clearedChoices by clearedChoices
    var statementBalance by statementBalance

    fun open(
        mobileSession: TandemMobileSession,
        clearedBalanceText: String,
    ) {
        clearedChoices = emptyMap()
        statementBalance = clearedBalanceText
        mobileSession.clearTransactionWriteMessage()
        showDialog = true
    }
}

@Composable
internal fun rememberAccountReconcileState(
    state: AppState,
    liveAccount: LiveAccountSummary?,
): AccountReconcileState {
    val panes = state.paneMemory
    val budgetId = state.selectedBudgetId
    val accountId = liveAccount?.id
    val showDialog =
        panes.rememberAcrossPanes(
            "reconcile-open",
            budgetId,
            accountId,
            saver = autoSaver<MutableState<Boolean>>(),
        ) { mutableStateOf(false) }
    val clearedChoices = panes.rememberAcrossPanes("reconcile-cleared", budgetId, accountId) { mutableStateOf(emptyMap<String, Boolean>()) }
    val statementBalance =
        panes.rememberAcrossPanes(
            "reconcile-balance",
            budgetId,
            accountId,
            saver = autoSaver<MutableState<String>>(),
        ) { mutableStateOf("") }
    return AccountReconcileState(showDialog, clearedChoices, statementBalance)
}
