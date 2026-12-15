@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.accounts

import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.accounts_import_pending_choose
import app.tandemforactual.ui.generated.resources.accounts_import_pick_account
import org.jetbrains.compose.resources.stringResource

/** Asks which account a statement belongs to; opening an account starts its import or opens its file picker. */
internal fun LazyListScope.pendingStatementItem(state: AppState) {
    val file = state.pendingStatementFile
    if (file == null && !state.choosingStatementAccount) return
    item(key = "pending-statement") {
        InlineMessage(
            if (file != null) {
                stringResource(Res.string.accounts_import_pending_choose, file.name)
            } else {
                stringResource(Res.string.accounts_import_pick_account)
            },
            InlineMessageKind.INFO,
            onDismiss = {
                state.pendingStatementFile = null
                state.choosingStatementAccount = false
            },
        )
    }
}

/** An account tapped while Accounts asks which one to import into: it gets the file picker, unless a file is waiting already. */
internal fun AppState.statementAccountTapped(accountId: String) {
    if (!choosingStatementAccount) return
    choosingStatementAccount = false
    if (pendingStatementFile == null) statementPickAccountId = accountId
}

/** Drops the menu's "pick an account" request when the person leaves Accounts or switches budget. */
@Composable
internal fun ForgetStatementAccountChoice(state: AppState) {
    DisposableEffect(state.selectedBudgetId) {
        onDispose { state.choosingStatementAccount = false }
    }
}
