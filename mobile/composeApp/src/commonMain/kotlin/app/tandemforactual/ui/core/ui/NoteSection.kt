@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.core.ui

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.autoSaver
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.ui.core.HIDDEN_AMOUNT
import app.tandemforactual.ui.core.NOTE_FIELD
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.budgetActionFeedbackMessage
import app.tandemforactual.ui.core.state.PaneMemory
import app.tandemforactual.ui.core.state.recordBody
import app.tandemforactual.ui.core.state.rememberAcrossPanes
import app.tandemforactual.ui.core.state.stringValue
import app.tandemforactual.ui.core.tags.rememberNoteTagLooks
import app.tandemforactual.ui.design.buttons.ActionButtonRow
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.buttons.TandemModalHeader
import app.tandemforactual.ui.design.cards.SurfaceCard
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.NoteText
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.design.sheets.DestructiveConfirmationDialog
import app.tandemforactual.ui.design.sheets.SheetCard
import app.tandemforactual.ui.design.sheets.TandemTaskSheet
import app.tandemforactual.ui.design.sheets.rememberDiscardChangesGuard
import app.tandemforactual.ui.design.templates.TextFieldCard
import app.tandemforactual.ui.design.templates.TextFieldOptions
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.debt_terms_save
import app.tandemforactual.ui.generated.resources.discard_changes_dismiss
import app.tandemforactual.ui.generated.resources.note_changed_confirm
import app.tandemforactual.ui.generated.resources.note_changed_message
import app.tandemforactual.ui.generated.resources.note_changed_removed
import app.tandemforactual.ui.generated.resources.note_changed_title
import app.tandemforactual.ui.generated.resources.note_edit
import app.tandemforactual.ui.generated.resources.note_empty_removes
import app.tandemforactual.ui.generated.resources.note_title
import app.tandemforactual.ui.generated.resources.setup_cancel
import app.tandemforactual.ui.generated.resources.transactions_add_note
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.NotebookPen
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/** A record's note from Actual, with an edit still waiting to sync shown in its place. */
internal fun noteWithPendingEdit(
    pending: Map<String, String>,
    record: BudgetRecordEntity?,
    id: String,
): String = pending[id] ?: record?.recordBody()?.stringValue(NOTE_FIELD).orEmpty()

private val MOVEMENT_LINE = Regex("^(- Reassigned ).+?( from .+ → .+ on .+)$", RegexOption.MULTILINE)

/** [note] as shown: with Hide amounts on, the amounts in the Reassigned lines Move money writes are hidden. */
internal fun noteForDisplay(
    note: String,
    hideAmounts: Boolean,
): String = if (hideAmounts) note.replace(MOVEMENT_LINE) { "${it.groupValues[1]}$HIDDEN_AMOUNT${it.groupValues[2]}" } else note

/** What a note belongs to: the sheet's [title], the [subject] shown under it, and how a draft is saved. */
internal class NoteEditor(
    val title: String,
    val subject: String,
    val placeholder: String,
    val readOnly: Boolean,
    val save: suspend (String) -> Boolean,
)

/** A note with tappable links and the budget's `#tags` drawn as chips in their saved colours. */
@Composable
internal fun TaggedNoteText(
    note: String,
    mobileSession: TandemMobileSession,
    budgetId: String,
    modifier: Modifier = Modifier,
) {
    NoteText(note, modifier, rememberNoteTagLooks(mobileSession, budgetId))
}

/** A note being edited: the [text] typed so far, and the note it [started] from. */
private class NoteDraft(
    editing: MutableState<Boolean>,
    text: MutableState<String>,
    started: MutableState<String>,
) {
    var editing by editing
    var text by text
    private var started by started

    fun open(note: String) {
        text = note
        started = note
        editing = true
    }

    /** Takes over a [note] that changed elsewhere, unless something was typed; Actual's open editor does so too. */
    fun follow(note: String) {
        if (editing && matches(started)) {
            text = note
            started = note
        }
    }

    fun matches(note: String): Boolean = text.trim() == note.trim()

    /** Whether closing would lose typed text that [note] doesn't hold. */
    fun hasChanges(note: String): Boolean = !matches(started) && !matches(note)

    /** Whether saving would replace a [note] that isn't the one this draft started from. */
    fun replacesNewer(note: String): Boolean = !matches(note) && started.trim() != note.trim()
}

@Composable
private fun rememberNoteDraft(
    panes: PaneMemory,
    stateKey: String,
): NoteDraft {
    val editing = panes.rememberAcrossPanes("note-open", stateKey, saver = autoSaver<MutableState<Boolean>>()) { mutableStateOf(false) }
    val text = panes.rememberAcrossPanes("note-text", stateKey, saver = autoSaver<MutableState<String>>()) { mutableStateOf("") }
    val started = panes.rememberAcrossPanes("note-started", stateKey, saver = autoSaver<MutableState<String>>()) { mutableStateOf("") }
    return remember(editing, text, started) { NoteDraft(editing, text, started) }
}

/** A note from Actual with tappable links and tags; an empty note offers "Add a note" unless the budget is read-only. */
@Composable
internal fun NoteSection(
    note: String,
    hideAmounts: Boolean,
    editor: NoteEditor,
    mobileSession: TandemMobileSession,
    budgetId: String,
    stateKey: String,
    panes: PaneMemory = remember { PaneMemory() },
) {
    val draft = rememberNoteDraft(panes, stateKey)
    LaunchedEffect(draft, note) { draft.follow(note) }
    val open = {
        mobileSession.feedback.clearBudgetActionMessage()
        draft.open(note)
    }
    when {
        note.isNotBlank() -> {
            SectionCard(
                stringResource(Res.string.note_title),
                action = if (editor.readOnly) null else stringResource(Res.string.note_edit),
                onClick = if (editor.readOnly) null else open,
            ) {
                TaggedNoteText(
                    noteForDisplay(note, hideAmounts),
                    mobileSession,
                    budgetId,
                    Modifier.fillMaxWidth().padding(horizontal = TandemSpacing.large, vertical = TandemSpacing.medium),
                )
            }
        }

        !editor.readOnly -> {
            SurfaceCard {
                ListRow(
                    stringResource(Res.string.transactions_add_note),
                    editor.placeholder,
                    leading = RowLeading.Icon(Lucide.NotebookPen),
                    onClick = open,
                )
            }
        }
    }
    NoteEditSheet(note, draft, editor, mobileSession) {
        TaggedNoteText(noteForDisplay(note, hideAmounts), mobileSession, budgetId)
    }
}

@Composable
private fun NoteEditSheet(
    note: String,
    draft: NoteDraft,
    editor: NoteEditor,
    mobileSession: TandemMobileSession,
    newerNote: @Composable () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val busy = mobileSession.isPerformingBudgetAction
    val replacesNewer = draft.replacesNewer(note)
    var confirming by remember(draft.editing, replacesNewer) { mutableStateOf(false) }
    val close = rememberDiscardChangesGuard(draft.hasChanges(note)) { draft.editing = false }
    val save: () -> Unit = { scope.launch { if (editor.save(draft.text)) draft.editing = false } }
    TandemTaskSheet(visible = draft.editing, onDismissRequest = { if (!busy) close() }, onDismissed = {}) {
        SheetCard(
            maxWidth = 520.dp,
            header = { TandemModalHeader(editor.title, close, enabled = !busy, leadingIcon = Lucide.NotebookPen) },
            actions = {
                NoteEditActions(busy, canSave = !editor.readOnly && !busy && !draft.matches(note), onCancel = close) {
                    if (replacesNewer) confirming = true else save()
                }
            },
        ) {
            Text(editor.subject, color = tandemPalette.muted, fontSize = TandemTypography.caption)
            TextFieldCard(
                stringResource(Res.string.note_title),
                draft.text,
                { draft.text = it },
                TextFieldOptions(placeholder = editor.placeholder, singleLine = false),
            )
            if (draft.text.isBlank() && !draft.matches(note)) {
                Text(stringResource(Res.string.note_empty_removes), color = tandemPalette.muted, fontSize = TandemTypography.caption)
            }
            budgetActionFeedbackMessage(mobileSession)
        }
    }
    if (confirming) {
        ReplaceNewerNoteDialog(note.isBlank(), newerNote, onKeepEditing = { confirming = false }) {
            confirming = false
            save()
        }
    }
}

@Composable
private fun NoteEditActions(
    busy: Boolean,
    canSave: Boolean,
    onCancel: () -> Unit,
    onSave: () -> Unit,
) {
    ActionButtonRow {
        TandemActionButton(
            stringResource(Res.string.setup_cancel),
            TandemActionButtonTone.NEUTRAL,
            enabled = !busy,
            onClick = onCancel,
        )
        TandemActionButton(
            stringResource(Res.string.debt_terms_save),
            TandemActionButtonTone.PRIMARY,
            icon = Lucide.Check,
            enabled = canSave,
            onClick = onSave,
        )
    }
}

/** Shows the note that changed while it was edited here, and asks before the draft replaces it. */
@Composable
private fun ReplaceNewerNoteDialog(
    removed: Boolean,
    newerNote: @Composable () -> Unit,
    onKeepEditing: () -> Unit,
    onReplace: () -> Unit,
) {
    DestructiveConfirmationDialog(
        title = stringResource(Res.string.note_changed_title),
        message = stringResource(if (removed) Res.string.note_changed_removed else Res.string.note_changed_message),
        confirmLabel = stringResource(Res.string.note_changed_confirm),
        dismissLabel = stringResource(Res.string.discard_changes_dismiss),
        content = if (removed) null else newerNote,
        onDismissRequest = onKeepEditing,
        onConfirm = onReplace,
    )
}
