@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.reports

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import app.tandemforactual.data.formula.FormulaBudget
import app.tandemforactual.data.formula.FormulaNumberFormat
import app.tandemforactual.data.store.BudgetDashboardCard
import app.tandemforactual.data.store.BudgetDisplaySettings
import app.tandemforactual.data.store.FORMULA_HELP_FUNCTIONS
import app.tandemforactual.data.store.FormulaCardDraft
import app.tandemforactual.data.store.FormulaCardMeta
import app.tandemforactual.data.store.FormulaCardResult
import app.tandemforactual.data.store.draft
import app.tandemforactual.data.store.evaluateFormulaCard
import app.tandemforactual.data.store.newFormulaCardDraft
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.budget.FormulaCardSave
import app.tandemforactual.ui.design.buttons.ActionButtonRow
import app.tandemforactual.ui.design.buttons.MIN_TOUCH_TARGET
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.buttons.TandemModalHeader
import app.tandemforactual.ui.design.sheets.SheetCard
import app.tandemforactual.ui.design.sheets.TandemTaskSheet
import app.tandemforactual.ui.design.sheets.rememberDiscardChangesGuard
import app.tandemforactual.ui.design.templates.TextFieldCard
import app.tandemforactual.ui.design.templates.TextFieldOptions
import app.tandemforactual.ui.design.theme.TandemShapes
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.reports_formula_added
import app.tandemforactual.ui.generated.resources.reports_formula_cancel
import app.tandemforactual.ui.generated.resources.reports_formula_delete
import app.tandemforactual.ui.generated.resources.reports_formula_deleted
import app.tandemforactual.ui.generated.resources.reports_formula_edit_title
import app.tandemforactual.ui.generated.resources.reports_formula_formula
import app.tandemforactual.ui.generated.resources.reports_formula_functions
import app.tandemforactual.ui.generated.resources.reports_formula_insert
import app.tandemforactual.ui.generated.resources.reports_formula_name
import app.tandemforactual.ui.generated.resources.reports_formula_name_placeholder
import app.tandemforactual.ui.generated.resources.reports_formula_new_title
import app.tandemforactual.ui.generated.resources.reports_formula_preview
import app.tandemforactual.ui.generated.resources.reports_formula_save
import app.tandemforactual.ui.generated.resources.reports_formula_saved
import app.tandemforactual.ui.generated.resources.reports_formula_saving
import app.tandemforactual.ui.generated.resources.session_formula_card_delete_failed
import app.tandemforactual.ui.generated.resources.session_formula_card_save_failed
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Trash2
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** Where the formula card editor sends its changes; each returns whether Actual's copy on this device changed. */
internal interface FormulaCardWrites {
    suspend fun save(
        pageId: String,
        cardId: String?,
        draft: FormulaCardDraft,
    ): FormulaCardSave?

    suspend fun undoSave(save: FormulaCardSave): Boolean

    suspend fun delete(cardId: String): Boolean

    suspend fun restore(cardId: String): Boolean

    /** Runs a save or delete with what follows it, so closing the editor can't cancel it; [failure] says it didn't work. */
    suspend fun finishing(
        failure: StringResource,
        write: suspend () -> Boolean,
    ) {
        write()
    }
}

/** What the editor needs from the screen around it. */
internal class FormulaEditorContext(
    val writes: FormulaCardWrites,
    val loadBudget: suspend () -> FormulaBudget?,
    val format: FormulaNumberFormat,
    val displaySettings: BudgetDisplaySettings?,
    val hideAmounts: Boolean,
    val busy: Boolean,
    val readOnly: Boolean,
    val showUndo: (UiText, suspend () -> Unit) -> Unit,
    val feedback: @Composable () -> Unit,
)

/** The card the editor is open for, or a new one on [pageId], and what has been typed so far. */
@Stable
internal class FormulaCardEditorState {
    var open by mutableStateOf(false)
        private set
    var pageId by mutableStateOf("")
        private set
    var cardId by mutableStateOf<String?>(null)
        private set
    var saved by mutableStateOf<FormulaCardMeta?>(null)
        private set
    var draft by mutableStateOf(newFormulaCardDraft())
    var formula by mutableStateOf(TextFieldValue())

    val current get() = draft.copy(formula = formula.text)

    val hasChanges get() = current != (saved?.draft() ?: newFormulaCardDraft())

    fun openNew(page: String) = start(page, null, null)

    fun openCard(
        page: String,
        card: BudgetDashboardCard,
    ) = start(page, card.id, card.formula)

    private fun start(
        page: String,
        id: String?,
        meta: FormulaCardMeta?,
    ) {
        pageId = page
        cardId = id
        saved = meta
        draft = meta?.draft() ?: newFormulaCardDraft()
        formula = TextFieldValue(draft.formula, TextRange(draft.formula.length))
        open = true
    }

    fun close() {
        open = false
    }

    /** Puts [snippet] where the cursor is, starting the formula with `=` when it is empty. */
    fun insert(snippet: String) {
        val text = formula.text
        val from = minOf(formula.selection.start, formula.selection.end).coerceIn(0, text.length)
        val to = maxOf(formula.selection.start, formula.selection.end).coerceIn(0, text.length)
        val added = (if (text.isEmpty()) "=" else "") + snippet
        formula = TextFieldValue(text.replaceRange(from, to, added), TextRange(from + added.length))
    }
}

@Composable
internal fun rememberFormulaCardEditorState(budgetId: String): FormulaCardEditorState = remember(budgetId) { FormulaCardEditorState() }

/** Creates or edits a formula card in Actual's format, with a live preview worked out as the card will be. */
@Composable
internal fun FormulaCardEditorSheet(
    editor: FormulaCardEditorState,
    context: FormulaEditorContext,
) {
    val scope = rememberCoroutineScope()
    val close = rememberDiscardChangesGuard(editor.hasChanges) { editor.close() }
    val guardedClose = { if (!context.busy) close() }
    val isNew = editor.cardId == null
    TandemTaskSheet(visible = editor.open, onDismissRequest = guardedClose, onDismissed = {}) {
        SheetCard(
            modifier = Modifier.heightIn(max = 760.dp),
            maxWidth = 560.dp,
            header = {
                TandemModalHeader(
                    title = stringResource(if (isNew) Res.string.reports_formula_new_title else Res.string.reports_formula_edit_title),
                    enabled = !context.busy,
                    onClose = guardedClose,
                )
            },
            actions = {
                FormulaEditorActions(isNew, context, guardedClose, onDelete = { scope.launch { delete(editor, context) } }) {
                    scope.launch { save(editor, context) }
                }
            },
        ) {
            FormulaEditorFields(editor)
            FormulaPreview(editor, context)
            FormulaQueriesSection(editor.draft.queries, { editor.draft = editor.draft.copy(queries = it) }, editor::insert)
            context.feedback()
        }
    }
}

private suspend fun save(
    editor: FormulaCardEditorState,
    context: FormulaEditorContext,
) {
    context.writes.finishing(Res.string.session_formula_card_save_failed) {
        val done = context.writes.save(editor.pageId, editor.cardId, editor.current)
        if (done != null) {
            editor.close()
            context.showUndo(uiText(if (done.added) Res.string.reports_formula_added else Res.string.reports_formula_saved)) {
                context.writes.undoSave(done)
            }
        }
        done != null
    }
}

private suspend fun delete(
    editor: FormulaCardEditorState,
    context: FormulaEditorContext,
) {
    val id = editor.cardId ?: return
    context.writes.finishing(Res.string.session_formula_card_delete_failed) {
        context.writes.delete(id).also { deleted ->
            if (deleted) {
                editor.close()
                context.showUndo(uiText(Res.string.reports_formula_deleted)) { context.writes.restore(id) }
            }
        }
    }
}

@Composable
private fun FormulaEditorFields(editor: FormulaCardEditorState) {
    TextFieldCard(
        stringResource(Res.string.reports_formula_name),
        editor.draft.name,
        { editor.draft = editor.draft.copy(name = it) },
        TextFieldOptions(placeholder = stringResource(Res.string.reports_formula_name_placeholder)),
    )
    TextFieldCard(
        stringResource(Res.string.reports_formula_formula),
        editor.formula,
        { editor.formula = it },
        TextFieldOptions(singleLine = false, monospace = true),
    )
    Text(stringResource(Res.string.reports_formula_functions), color = tandemPalette.muted, fontSize = TandemTypography.caption)
    InsertChips(FORMULA_HELP_FUNCTIONS) { editor.insert("$it(") }
}

/** Snippets to tap into the formula, such as a function name or a query. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun InsertChips(
    labels: List<String>,
    onInsert: (String) -> Unit,
) {
    val palette = tandemPalette
    val shape = RoundedCornerShape(TandemShapes.control)
    FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(TandemSpacing.extraSmall),
        verticalArrangement = Arrangement.spacedBy(TandemSpacing.extraSmall),
    ) {
        labels.forEach { label ->
            val insertLabel = stringResource(Res.string.reports_formula_insert, label)
            Text(
                label,
                Modifier
                    .heightIn(min = MIN_TOUCH_TARGET)
                    .clip(shape)
                    .background(palette.raised)
                    .border(1.dp, palette.border, shape)
                    .clickable(role = Role.Button, onClickLabel = insertLabel) { onInsert(label) }
                    .padding(horizontal = TandemSpacing.medium, vertical = TandemSpacing.medium)
                    .wrapContentHeight(),
                color = palette.text,
                fontSize = TandemTypography.compactBody,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Medium,
            )
        }
    }
}

/** The card's result as it will show, worked out again shortly after each change. */
@Composable
private fun FormulaPreview(
    editor: FormulaCardEditorState,
    context: FormulaEditorContext,
) {
    val budget by produceState<FormulaBudget?>(null, editor.open) { if (editor.open) value = context.loadBudget() }
    val meta = editor.current.applyTo(editor.saved)
    val result by produceState<FormulaCardResult?>(null, meta, budget, context.format) {
        val loaded = budget ?: return@produceState
        delay(PREVIEW_DELAY_MS)
        value = withContext(Dispatchers.Default) { evaluateFormulaCard(meta, loaded, context.format) }
    }
    val palette = tandemPalette
    val shape = RoundedCornerShape(TandemShapes.medium)
    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(palette.raised)
            .border(1.dp, palette.border, shape)
            .padding(TandemSpacing.medium)
            .animateContentSize()
            .semantics { liveRegion = LiveRegionMode.Polite },
        verticalArrangement = Arrangement.spacedBy(TandemSpacing.extraSmall),
    ) {
        Text(stringResource(Res.string.reports_formula_preview), color = palette.muted, fontSize = TandemTypography.caption)
        FormulaResultText(meta, result, context.displaySettings, context.hideAmounts)
    }
}

@Composable
private fun FormulaEditorActions(
    isNew: Boolean,
    context: FormulaEditorContext,
    onCancel: () -> Unit,
    onDelete: () -> Unit,
    onSave: () -> Unit,
) {
    ActionButtonRow {
        if (isNew) {
            TandemActionButton(
                stringResource(Res.string.reports_formula_cancel),
                TandemActionButtonTone.NEUTRAL,
                enabled = !context.busy,
                onClick = onCancel,
            )
        } else {
            TandemActionButton(
                stringResource(Res.string.reports_formula_delete),
                TandemActionButtonTone.DESTRUCTIVE,
                icon = Lucide.Trash2,
                enabled = !context.busy && !context.readOnly,
                onClick = onDelete,
            )
        }
        TandemActionButton(
            stringResource(if (context.busy) Res.string.reports_formula_saving else Res.string.reports_formula_save),
            TandemActionButtonTone.PRIMARY,
            icon = Lucide.Check,
            enabled = !context.busy && !context.readOnly,
            loading = context.busy,
            onClick = onSave,
        )
    }
}

private const val PREVIEW_DELAY_MS = 150L
