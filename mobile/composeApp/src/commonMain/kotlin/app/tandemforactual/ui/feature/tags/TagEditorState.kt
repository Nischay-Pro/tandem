package app.tandemforactual.ui.feature.tags

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import app.tandemforactual.data.store.BudgetTag
import app.tandemforactual.ui.core.session.budget.TagDraft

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
internal fun rememberTagEditorState(budgetId: String): TagEditorState = remember(budgetId) { TagEditorState() }

private fun BudgetTag.asDraft() = TagDraft(name, color, description.orEmpty(), hidden)
