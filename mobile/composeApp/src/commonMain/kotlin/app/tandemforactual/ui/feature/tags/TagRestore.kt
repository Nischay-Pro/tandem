@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.tags

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import app.tandemforactual.data.store.BudgetTag
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.budget.TagDraft
import app.tandemforactual.ui.core.session.showsBudget
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.readSaved
import app.tandemforactual.ui.core.ui.FormSnapshotEffect
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.form_changed_elsewhere

/** The tag being edited when the system ended the app: the tag as opened, empty for a new one, and as edited. */
internal class TagRestore(
    val tagId: String,
    val base: TagDraft,
    val draft: TagDraft,
    val confirmingDelete: Boolean,
) {
    companion object {
        fun decode(saved: List<Any?>): TagRestore? =
            readSaved(saved) {
                val id = string()
                val base = tagDraftOf(list())
                val draft = tagDraftOf(list())
                val confirming = bool()
                if (base != null && draft != null) TagRestore(id, base, draft, confirming) else null
            }
    }
}

internal fun TagDraft.encode(): List<Any?> = listOf(name, color, description, hidden)

private fun tagDraftOf(saved: List<*>): TagDraft? = readSaved(saved) { TagDraft(string(), nullableString(), string(), bool()) }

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
