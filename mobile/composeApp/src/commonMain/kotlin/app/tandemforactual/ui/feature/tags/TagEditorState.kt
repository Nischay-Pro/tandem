package app.tandemforactual.ui.feature.tags

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import app.tandemforactual.data.store.BudgetTag
import app.tandemforactual.ui.core.session.budget.TagDraft
import app.tandemforactual.ui.core.state.AppState

/** Which tag the editor is open for, a new one when [target] is [NEW], and the details being typed. */
@Stable
internal class TagEditorState {
    var target by mutableStateOf<BudgetTag?>(null)
    var draft by mutableStateOf(TagDraft("", null, ""))
    var confirmingDelete by mutableStateOf(false)

    val isNew get() = target === NEW

    val deleting: BudgetTag? get() = target?.takeIf { !isNew && confirmingDelete }

    val changed: Boolean
        get() = target.let { it == null || isNew || draft != it.asDraft() }

    val hasChanges: Boolean
        get() =
            if (isNew) {
                draft.name.isNotBlank() || draft.color != null || draft.description.isNotBlank() || draft.hidden
            } else {
                target?.let { draft != it.asDraft() } ?: false
            }

    /** A restored editor still waiting for its tag to be read. */
    var pending: TagRestore? = null

    /** The editor as plain values for the system to restore, or null while it is closed. */
    fun snapshot(): List<Any?>? =
        target?.let { open ->
            val base = if (isNew) TagDraft("", null, "") else open.asDraft()
            listOf(open.id, base.encode(), draft.encode(), confirmingDelete)
        }

    /** Applies what was restored once its tag is read; true when the tag changed on another device and the edit was dropped. */
    fun settle(
        tags: List<BudgetTag>,
        read: Boolean,
    ): Boolean {
        val restored = pending ?: return false
        val tag = tags.firstOrNull { it.id == restored.tagId }
        val ready = restored.tagId.isEmpty() || tag != null
        if (ready || read) pending = null
        val changed = ready && tag != null && tag.asDraft() != restored.base
        if (ready && !changed) {
            if (tag == null) openNew() else openExisting(tag)
            confirmingDelete = tag != null && restored.confirmingDelete
            draft = restored.draft
        }
        return changed
    }

    fun openNew() {
        draft = TagDraft("", null, "")
        confirmingDelete = false
        target = NEW
    }

    fun openExisting(tag: BudgetTag) {
        draft = tag.asDraft()
        confirmingDelete = false
        target = tag
    }

    fun close() {
        target = null
        confirmingDelete = false
    }

    companion object {
        val NEW = BudgetTag("", "", null, null, false)
    }
}

@Composable
internal fun rememberTagEditorState(state: AppState): TagEditorState {
    val budgetId = state.selectedBudgetId
    return remember(budgetId) {
        TagEditorState().also { editor ->
            editor.pending = state.formSnapshots.take(TAG_EDITOR_FORM, budgetId)?.let(TagRestore::decode)
        }
    }
}

internal const val TAG_EDITOR_FORM = "tag-editor"

private fun BudgetTag.asDraft() = TagDraft(name, color, description.orEmpty(), hidden)
