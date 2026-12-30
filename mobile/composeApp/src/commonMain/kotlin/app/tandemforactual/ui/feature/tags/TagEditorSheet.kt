@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.tags

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import app.tandemforactual.data.actual.ACTUAL_TAG_COLORS
import app.tandemforactual.data.store.BudgetTag
import app.tandemforactual.data.store.noteTagName
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.budget.createBudgetTag
import app.tandemforactual.ui.core.session.budget.deleteBudgetTag
import app.tandemforactual.ui.core.session.budget.saveBudgetTag
import app.tandemforactual.ui.core.session.budgetActionFeedbackMessage
import app.tandemforactual.ui.core.session.finishingEdit
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.tags.tagColor
import app.tandemforactual.ui.core.ui.ClosedWhenSubmitted
import app.tandemforactual.ui.core.ui.maskedName
import app.tandemforactual.ui.core.ui.submitting
import app.tandemforactual.ui.design.buttons.ActionButtonRow
import app.tandemforactual.ui.design.buttons.MIN_TOUCH_TARGET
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
import app.tandemforactual.ui.generated.resources.session_tag_delete_failed
import app.tandemforactual.ui.generated.resources.session_tag_save_failed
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

/** Creates or edits a tag the way Actual's tag page does: name, color, description and whether it is hidden. */
@Composable
internal fun TagEditorSheet(
    editor: TagEditorState,
    tags: List<BudgetTag>,
    state: AppState,
    mobileSession: TandemMobileSession,
) {
    val busy = mobileSession.isPerformingBudgetAction
    ClosedWhenSubmitted(state, mobileSession, "tag-editor", editor::close)
    val target = editor.target
    var shownTarget by remember { mutableStateOf(target) }
    if (target != null) shownTarget = target
    val shownIsNew = shownTarget === TagEditorState.NEW
    val scope = rememberCoroutineScope()
    val password = state.encryptedPassword.takeIf { it.isNotBlank() }
    val draft = editor.draft
    val name = noteTagName(draft.name)
    val taken = name != null && tags.any { it.name == name && it.id != shownTarget?.id }
    val requestDismiss = rememberDiscardChangesGuard(hasChanges = editor.hasChanges) { editor.close() }
    val guardedClose = { if (!busy) requestDismiss() }
    val canSave = !state.readOnlyMode && !busy && name != null && !taken && editor.changed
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
                    val budgetId = state.selectedBudgetId
                    scope.launch { saveTag(state, editor, mobileSession, budgetId, tagId, password) }
                }
            },
        ) {
            TagEditorFields(editor, shownIsNew, name, taken, shownTarget)
            budgetActionFeedbackMessage(mobileSession)
        }
    }
    editor.deleting?.let { tag ->
        DeleteTagDialog(tag, busy, state.readOnlyMode, onDismiss = { editor.confirmingDelete = false }) {
            val budgetId = state.selectedBudgetId
            scope.launch {
                val deleted =
                    mobileSession.finishingEdit(budgetId, Res.string.session_tag_delete_failed) { budget ->
                        mobileSession.budgetEdits.deleteBudgetTag(budget, tag.id, password)
                    }
                if (deleted) editor.close()
            }
        }
    }
}

private suspend fun saveTag(
    state: AppState,
    editor: TagEditorState,
    mobileSession: TandemMobileSession,
    budgetId: String,
    tagId: String,
    password: String?,
) {
    val draft = editor.draft
    val isNew = editor.isNew
    val saved =
        state.submitting("tag-editor") {
            mobileSession.finishingEdit(budgetId, Res.string.session_tag_save_failed) { budget ->
                if (isNew) {
                    mobileSession.budgetEdits.createBudgetTag(budget, draft, password)
                } else {
                    mobileSession.budgetEdits.saveBudgetTag(budget, tagId, draft, password)
                }
            }
        }
    if (saved) editor.close()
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
                stringResource(Res.string.tags_rename_notice, maskedName(target.name)),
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

/** The gap that spreads as many [swatchPx] swatches as fit, at least [minGapPx] apart, across [widthPx] edge to edge. */
internal fun swatchGapPx(
    widthPx: Int,
    swatchPx: Int,
    minGapPx: Int,
): Int {
    val perRow = ((widthPx + minGapPx) / (swatchPx + minGapPx)).coerceAtLeast(1)
    return if (perRow == 1) minGapPx else (widthPx - swatchPx * perRow) / (perRow - 1)
}

/** The theme's own color first, then Actual's swatches, in columns that line up with both edges of the fields above. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ColorChoices(
    selected: String?,
    onSelect: (String?) -> Unit,
) {
    Text(stringResource(Res.string.tags_color), color = tandemPalette.muted, fontSize = TandemTypography.caption)
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val density = LocalDensity.current
        val gap =
            with(density) {
                swatchGapPx(constraints.maxWidth, MIN_TOUCH_TARGET.roundToPx(), TandemSpacing.extraSmall.roundToPx()).toDp()
            }
        FlowRow(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(gap),
            verticalArrangement = Arrangement.spacedBy(TandemSpacing.extraSmall),
        ) {
            ColorSwatch(tandemPalette.accent, selected == null, stringResource(Res.string.tags_color_default)) { onSelect(null) }
            ACTUAL_TAG_COLORS.forEach { hex ->
                val color = tagColor(hex) ?: return@forEach
                ColorSwatch(color, selected.equals(hex, ignoreCase = true), stringResource(Res.string.tags_color_swatch, hex)) {
                    onSelect(hex)
                }
            }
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
    ActionButtonRow {
        if (isNew) {
            TandemActionButton(
                stringResource(Res.string.tags_cancel),
                TandemActionButtonTone.NEUTRAL,
                enabled = !busy,
                onClick = onCancel,
            )
        } else {
            TandemActionButton(
                stringResource(Res.string.tags_delete),
                TandemActionButtonTone.DESTRUCTIVE,
                icon = Lucide.Trash2,
                enabled = !busy && !readOnly,
            ) { editor.confirmingDelete = true }
        }
        TandemActionButton(
            stringResource(if (busy) Res.string.tags_saving else Res.string.tags_save),
            TandemActionButtonTone.PRIMARY,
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
        title = stringResource(Res.string.tags_delete_title, maskedName(tag.name)),
        message = stringResource(Res.string.tags_delete_message, maskedName(tag.name)),
        confirmLabel = stringResource(if (busy) Res.string.tags_deleting else Res.string.tags_delete),
        dismissLabel = stringResource(Res.string.tags_keep),
        enabled = !busy && !readOnly,
        onDismissRequest = { if (!busy) onDismiss() },
        onConfirm = onConfirm,
    )
}
