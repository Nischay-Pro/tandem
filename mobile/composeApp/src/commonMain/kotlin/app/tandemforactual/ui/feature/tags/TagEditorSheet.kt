@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.tags

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.tandemforactual.data.actual.ACTUAL_TAG_COLORS
import app.tandemforactual.data.store.BudgetTag
import app.tandemforactual.data.store.noteTagName
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.budget.TagDraft
import app.tandemforactual.ui.core.session.budget.createBudgetTag
import app.tandemforactual.ui.core.session.budget.deleteBudgetTag
import app.tandemforactual.ui.core.session.budget.saveBudgetTag
import app.tandemforactual.ui.core.session.budgetActionFeedbackMessage
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.tags.tagColor
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.buttons.TandemModalHeader
import app.tandemforactual.ui.design.inputs.ColorSwatch
import app.tandemforactual.ui.design.inputs.TagPill
import app.tandemforactual.ui.design.sheets.DestructiveConfirmationDialog
import app.tandemforactual.ui.design.sheets.SheetCard
import app.tandemforactual.ui.design.sheets.TandemTaskSheet
import app.tandemforactual.ui.design.sheets.rememberDiscardChangesGuard
import app.tandemforactual.ui.design.templates.TextFieldCard
import app.tandemforactual.ui.design.templates.TextFieldOptions
import app.tandemforactual.ui.design.templates.ToggleRow
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.tags_cancel
import app.tandemforactual.ui.generated.resources.tags_color
import app.tandemforactual.ui.generated.resources.tags_color_default
import app.tandemforactual.ui.generated.resources.tags_color_swatch
import app.tandemforactual.ui.generated.resources.tags_delete
import app.tandemforactual.ui.generated.resources.tags_delete_message
import app.tandemforactual.ui.generated.resources.tags_delete_title
import app.tandemforactual.ui.generated.resources.tags_deleting
import app.tandemforactual.ui.generated.resources.tags_description
import app.tandemforactual.ui.generated.resources.tags_edit
import app.tandemforactual.ui.generated.resources.tags_hide
import app.tandemforactual.ui.generated.resources.tags_hide_detail
import app.tandemforactual.ui.generated.resources.tags_keep
import app.tandemforactual.ui.generated.resources.tags_name
import app.tandemforactual.ui.generated.resources.tags_name_taken
import app.tandemforactual.ui.generated.resources.tags_new
import app.tandemforactual.ui.generated.resources.tags_rename_notice
import app.tandemforactual.ui.generated.resources.tags_save
import app.tandemforactual.ui.generated.resources.tags_saving
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Trash2
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/** Which tag the editor is open for, a new one when [target] is [NEW], and the details being typed. */
@Stable
internal class TagEditorState {
    var target by mutableStateOf<BudgetTag?>(null)
    var draft by mutableStateOf(TagDraft("", null, ""))
    var confirmingDelete by mutableStateOf(false)

    val isNew get() = target === NEW

    fun openNew() {
        draft = TagDraft("", null, "")
        confirmingDelete = false
        target = NEW
    }

    fun openExisting(tag: BudgetTag) {
        draft = TagDraft(tag.name, tag.color, tag.description.orEmpty(), tag.hidden)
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

/** Creates or edits a tag the way Actual's tag page does: name, color, description and whether it is hidden. */
@Composable
internal fun TagEditorSheet(
    editor: TagEditorState,
    tags: List<BudgetTag>,
    state: AppState,
    mobileSession: TandemMobileSession,
) {
    val busy = mobileSession.isPerformingBudgetAction
    val target = editor.target
    var shownTarget by remember { mutableStateOf(target) }
    if (target != null) shownTarget = target
    val shownIsNew = shownTarget === TagEditorState.NEW
    val scope = rememberCoroutineScope()
    val password = state.encryptedPassword.takeIf { it.isNotBlank() }
    val draft = editor.draft
    val name = noteTagName(draft.name)
    val taken = name != null && tags.any { it.name == name && it.id != shownTarget?.id }
    val changed =
        target == null || editor.isNew || draft != TagDraft(target.name, target.color, target.description.orEmpty(), target.hidden)
    val hasChanges =
        if (editor.isNew) {
            draft.name.isNotBlank() || draft.color != null || draft.description.isNotBlank() || draft.hidden
        } else {
            target != null && draft != TagDraft(target.name, target.color, target.description.orEmpty(), target.hidden)
        }
    val requestDismiss = rememberDiscardChangesGuard(hasChanges = hasChanges) { editor.close() }
    val guardedClose = { if (!busy) requestDismiss() }
    val canSave = !state.readOnlyMode && !busy && name != null && !taken && changed
    TandemTaskSheet(visible = target != null, onDismissRequest = guardedClose, onDismissed = { shownTarget = null }) {
        SheetCard(
            maxWidth = 480.dp,
            header = {
                TandemModalHeader(
                    title = stringResource(if (shownIsNew) Res.string.tags_new else Res.string.tags_edit),
                    enabled = !busy,
                    onClose = guardedClose,
                )
            },
            actions = {
                TagEditorActions(editor, shownIsNew, canSave, busy, state.readOnlyMode, guardedClose) {
                    val tagId = target?.id ?: return@TagEditorActions
                    scope.launch {
                        val saved =
                            if (editor.isNew) {
                                mobileSession.budgetEdits.createBudgetTag(state.selectedBudgetId, draft, password)
                            } else {
                                mobileSession.budgetEdits.saveBudgetTag(state.selectedBudgetId, tagId, draft, password)
                            }
                        if (saved) editor.close()
                    }
                }
            },
        ) {
            TagEditorFields(editor, shownIsNew, name, taken, shownTarget)
            budgetActionFeedbackMessage(mobileSession)
        }
    }
    if (target != null && !editor.isNew && editor.confirmingDelete) {
        DeleteTagDialog(target, busy, state.readOnlyMode, onDismiss = { editor.confirmingDelete = false }) {
            scope.launch {
                if (mobileSession.budgetEdits.deleteBudgetTag(state.selectedBudgetId, target.id, password)) editor.close()
            }
        }
    }
}

@Composable
private fun TagEditorFields(
    editor: TagEditorState,
    isNew: Boolean,
    name: String?,
    taken: Boolean,
    target: BudgetTag?,
) {
    val draft = editor.draft
    TagPill(name ?: draft.name.trim().ifEmpty { "…" }, tagColor(draft.color), hidden = draft.hidden)
    TextFieldCard(stringResource(Res.string.tags_name), draft.name, { editor.draft = draft.copy(name = it) })
    when {
        taken -> {
            Hint(stringResource(Res.string.tags_name_taken), error = true)
        }

        target != null && !isNew && name != null && name != target.name -> {
            Hint(
                stringResource(Res.string.tags_rename_notice, target.name),
            )
        }
    }
    TextFieldCard(
        stringResource(Res.string.tags_description),
        draft.description,
        { editor.draft = draft.copy(description = it) },
        TextFieldOptions(singleLine = false),
    )
    ColorChoices(draft.color) { editor.draft = draft.copy(color = it) }
    if (!isNew) {
        ToggleRow(stringResource(Res.string.tags_hide), stringResource(Res.string.tags_hide_detail), draft.hidden) {
            editor.draft = draft.copy(hidden = it)
        }
    }
}

@Composable
private fun Hint(
    text: String,
    error: Boolean = false,
) {
    val palette = tandemPalette
    Text(text, color = if (error) palette.negative else palette.muted, fontSize = TandemTypography.caption)
}

/** The theme's own color first, then Actual's swatches. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ColorChoices(
    selected: String?,
    onSelect: (String?) -> Unit,
) {
    Text(stringResource(Res.string.tags_color), color = tandemPalette.muted, fontSize = TandemTypography.caption)
    FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(TandemSpacing.extraSmall),
        verticalArrangement = Arrangement.spacedBy(TandemSpacing.extraSmall),
    ) {
        ColorSwatch(tandemPalette.accent, selected == null, stringResource(Res.string.tags_color_default)) { onSelect(null) }
        ACTUAL_TAG_COLORS.forEach { hex ->
            val color = tagColor(hex) ?: return@forEach
            ColorSwatch(color, selected.equals(hex, ignoreCase = true), stringResource(Res.string.tags_color_swatch, hex)) { onSelect(hex) }
        }
    }
}

@Composable
private fun TagEditorActions(
    editor: TagEditorState,
    isNew: Boolean,
    canSave: Boolean,
    busy: Boolean,
    readOnly: Boolean,
    onCancel: () -> Unit,
    onSave: () -> Unit,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(TandemSpacing.medium), verticalAlignment = Alignment.CenterVertically) {
        if (isNew) {
            TandemActionButton(
                stringResource(Res.string.tags_cancel),
                TandemActionButtonTone.NEUTRAL,
                modifier = Modifier.weight(1f),
                enabled = !busy,
                onClick = onCancel,
            )
        } else {
            TandemActionButton(
                stringResource(Res.string.tags_delete),
                TandemActionButtonTone.DESTRUCTIVE,
                modifier = Modifier.weight(1f),
                icon = Lucide.Trash2,
                enabled = !busy && !readOnly,
            ) { editor.confirmingDelete = true }
        }
        TandemActionButton(
            stringResource(if (busy) Res.string.tags_saving else Res.string.tags_save),
            TandemActionButtonTone.PRIMARY,
            modifier = Modifier.weight(1f),
            icon = Lucide.Check,
            enabled = canSave,
            loading = busy,
            onClick = onSave,
        )
    }
}

@Composable
private fun DeleteTagDialog(
    tag: BudgetTag,
    busy: Boolean,
    readOnly: Boolean,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    DestructiveConfirmationDialog(
        title = stringResource(Res.string.tags_delete_title, tag.name),
        message = stringResource(Res.string.tags_delete_message, tag.name),
        confirmLabel = stringResource(if (busy) Res.string.tags_deleting else Res.string.tags_delete),
        dismissLabel = stringResource(Res.string.tags_keep),
        enabled = !busy && !readOnly,
        onDismissRequest = { if (!busy) onDismiss() },
        onConfirm = onConfirm,
    )
}
