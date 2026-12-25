@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.planning.loadDraftPhoto
import app.tandemforactual.ui.core.session.transactions.draftSaved
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.form_not_saved_yet

/**
 * Once a new-transaction draft the system restored can be looked up: closes it quietly when its entry was saved before the
 * app ended, and otherwise keeps it, with its photo, and a note that it isn't saved yet. Saving it again uses the same id, so it can't add twice.
 */
@Composable
internal fun SavedDraftCheck(
    state: AppState,
    mobileSession: TandemMobileSession,
    close: () -> Unit,
) {
    val bound = !state.selectedBudgetEncrypted || mobileSession.boundEncryptedBudgetId == state.selectedBudgetId
    val ready = mobileSession.repository != null && bound
    DisposableEffect(Unit) { onDispose { state.newTransactionRestoredUnchecked = false } }
    LaunchedEffect(ready, state.newTransactionRestoredUnchecked) {
        if (!ready || !state.newTransactionRestoredUnchecked) return@LaunchedEffect
        val id = state.newTransactionSubmissionId
        if (id.isBlank()) {
            state.newTransactionRestoredUnchecked = false
            return@LaunchedEffect
        }
        val saved = mobileSession.transactions.draftSaved(state.selectedBudgetId, id) ?: return@LaunchedEffect
        if (saved) {
            state.newTransactionRestoredUnchecked = false
            close()
        } else {
            state.transactionReceiptPhoto = state.transactionReceiptPhoto ?: mobileSession.loadDraftPhoto(state.selectedBudgetId, id)
            val message = uiText(Res.string.form_not_saved_yet)
            mobileSession.transactions.showSaveNotice(state.selectedBudgetId, null, message, InlineMessageKind.INFO, null)
            state.newTransactionRestoredUnchecked = false
        }
    }
}
