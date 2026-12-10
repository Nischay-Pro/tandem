@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.app.shell

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import app.tandemforactual.ui.app.isTransactionForm
import app.tandemforactual.ui.app.navigationRoutes
import app.tandemforactual.ui.core.platform.PickedStatementFile
import app.tandemforactual.ui.core.platform.rememberFileDropTarget
import app.tandemforactual.ui.core.platform.rememberStatementFilePicker
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.feature.auth.needsEncryptedBudgetUnlock

/**
 * Files dropped on the app: a statement starts the import for the account on screen, or opens Accounts to choose one,
 * and a receipt photo opens a new transaction filled from it.
 */
@Composable
internal fun rememberShellFileDrop(ctx: ShellContext): Modifier {
    val state = ctx.state
    val ready =
        state.selectedBudgetId.isNotBlank() &&
            !state.readOnlyMode &&
            !ctx.transactionSheetActive &&
            !needsEncryptedBudgetUnlock(state, ctx.route)
    val canAddTransactions = ready && ctx.shell.liveAccounts.any { !it.offBudget }
    return rememberFileDropTarget(
        onStatement = if (ready) ctx::openStatement else null,
        onImage =
            if (canAddTransactions) {
                { photo ->
                    state.pendingReceiptPhoto = photo
                    state.menuOpen = false
                    if (!ctx.route.isTransactionForm()) ctx.navigation.newTransaction(null)
                }
            } else {
                null
            },
    )
}

/** Starts the import for the account on screen, or opens Accounts to choose one. */
private fun ShellContext.openStatement(file: PickedStatementFile) {
    state.pendingStatementFile = file
    if (route != AppRoute.ACCOUNT_DETAIL && route != AppRoute.ACCOUNTS) {
        state.menuOpen = false
        val isTab = AppRoute.ACCOUNTS in navigationRoutes(state.interfaceMode)
        if (isTab) navigation.selectTab(AppRoute.ACCOUNTS) else navigation.open(AppRoute.ACCOUNTS)
    }
}

/** Opens the file picker when the menu bar asks for a statement, then imports the picked file like a dropped one. */
@Composable
internal fun ShellStatementPicker(ctx: ShellContext) {
    val currentCtx by rememberUpdatedState(ctx)
    val pick = rememberStatementFilePicker { file -> currentCtx.openStatement(file) }
    LaunchedEffect(ctx.shell.statementPickRequested) {
        if (!currentCtx.shell.statementPickRequested) return@LaunchedEffect
        currentCtx.shell.statementPickRequested = false
        pick()
    }
}

/** Receipt photos dropped on the new transaction sheet, which covers the app's own drop target while it's open. */
@Composable
internal fun rememberTransactionSheetFileDrop(ctx: ShellContext): Modifier =
    rememberFileDropTarget(
        onStatement = null,
        onImage = if (ctx.route == AppRoute.NEW_TRANSACTION) ({ photo -> ctx.state.pendingReceiptPhoto = photo }) else null,
    )
