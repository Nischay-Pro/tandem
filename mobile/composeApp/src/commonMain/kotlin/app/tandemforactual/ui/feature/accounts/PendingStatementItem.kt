package app.tandemforactual.ui.feature.accounts

import androidx.compose.foundation.lazy.LazyListScope
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.accounts_import_pending_choose
import org.jetbrains.compose.resources.stringResource

/** Asks which account a dropped or shared statement belongs to; opening an account starts its import. */
internal fun LazyListScope.pendingStatementItem(state: AppState) {
    val file = state.pendingStatementFile ?: return
    item(key = "pending-statement") {
        InlineMessage(
            stringResource(Res.string.accounts_import_pending_choose, file.name),
            InlineMessageKind.INFO,
            onDismiss = { state.pendingStatementFile = null },
        )
    }
}
