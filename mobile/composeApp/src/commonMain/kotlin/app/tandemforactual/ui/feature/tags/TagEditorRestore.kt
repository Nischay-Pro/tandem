@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.tags

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import app.tandemforactual.data.store.BudgetTag
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.showsBudget
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.ui.FormSnapshotEffect
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.form_changed_elsewhere

/** Keeps the open tag editor for the system to restore, and applies a restored one once its tag is read. */
@Composable
internal fun TagEditorRestoreEffect(
    state: AppState,
    mobileSession: TandemMobileSession,
    editor: TagEditorState,
    tags: List<BudgetTag>,
) {
    FormSnapshotEffect(state, TAG_EDITOR_FORM) { editor.snapshot() }
    val read = mobileSession.showsBudget(state.selectedBudgetId)
    LaunchedEffect(tags, read) {
        if (editor.settle(tags, read)) {
            mobileSession.feedback.setBudgetActionMessage(uiText(Res.string.form_changed_elsewhere), InlineMessageKind.INFO)
        }
    }
}
