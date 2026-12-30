@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import app.tandemforactual.data.planning.CustomPaymentFormat
import app.tandemforactual.ui.core.format.MarkedPart
import app.tandemforactual.ui.core.format.PaymentPart
import app.tandemforactual.ui.core.format.PaymentTextFormat
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.describeReadPayment
import app.tandemforactual.ui.core.format.markWord
import app.tandemforactual.ui.core.format.markedParts
import app.tandemforactual.ui.core.format.messageWords
import app.tandemforactual.ui.core.format.paymentFormatProblem
import app.tandemforactual.ui.core.format.paymentPattern
import app.tandemforactual.ui.core.format.readPaymentText
import app.tandemforactual.ui.core.format.resolve
import app.tandemforactual.ui.core.format.suggestedParts
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.finishing
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.formatCurrency
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.buttons.TandemModalHeader
import app.tandemforactual.ui.design.buttons.TouchTarget
import app.tandemforactual.ui.design.buttons.TouchTargetAction
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.sheets.ConfirmedDestructiveButton
import app.tandemforactual.ui.design.sheets.DestructiveConfirmation
import app.tandemforactual.ui.design.sheets.SheetCard
import app.tandemforactual.ui.design.sheets.TandemTaskSheet
import app.tandemforactual.ui.design.sheets.rememberFormDiscardGuard
import app.tandemforactual.ui.design.templates.TextFieldCard
import app.tandemforactual.ui.design.templates.TextFieldOptions
import app.tandemforactual.ui.design.templates.ToggleRow
import app.tandemforactual.ui.design.theme.TandemShapes
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.payment_format_change_failed
import app.tandemforactual.ui.generated.resources.payment_format_delete
import app.tandemforactual.ui.generated.resources.payment_format_delete_confirm
import app.tandemforactual.ui.generated.resources.payment_format_delete_dismiss
import app.tandemforactual.ui.generated.resources.payment_format_delete_message
import app.tandemforactual.ui.generated.resources.payment_format_delete_title
import app.tandemforactual.ui.generated.resources.payment_format_name_placeholder
import app.tandemforactual.ui.generated.resources.payment_format_paste_to_start
import app.tandemforactual.ui.generated.resources.payment_format_pattern
import app.tandemforactual.ui.generated.resources.payment_format_reads
import app.tandemforactual.ui.generated.resources.payment_format_sample
import app.tandemforactual.ui.generated.resources.payment_format_sample_placeholder
import app.tandemforactual.ui.generated.resources.payment_format_tap_amount
import app.tandemforactual.ui.generated.resources.payment_format_tap_label
import app.tandemforactual.ui.generated.resources.payment_format_title
import app.tandemforactual.ui.generated.resources.payment_format_write_pattern
import app.tandemforactual.ui.generated.resources.payment_format_write_pattern_detail
import app.tandemforactual.ui.generated.resources.payment_part_marked
import app.tandemforactual.ui.generated.resources.sync_history_field_name
import app.tandemforactual.ui.generated.resources.tap_to_pay_save
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Trash2
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/**
 * Teaches Tandem a payment message by example: paste one, tap a label and then the words it covers, and Tandem writes
 * the pattern. A pattern that didn't come from marked words opens in the pattern field instead.
 */
@Composable
internal fun PaymentFormatSheet(
    initial: CustomPaymentFormat,
    existing: Boolean,
    state: AppState,
    mobileSession: TandemMobileSession,
    onClose: () -> Unit,
) {
    val recovered = remember(initial.id) { markedParts(initial.pattern, initial.sample) }
    var name by remember(initial.id) { mutableStateOf(initial.name) }
    var sample by remember(initial.id) { mutableStateOf(initial.sample) }
    var marks by remember(initial.id) { mutableStateOf(recovered) }
    var selected by remember(initial.id) { mutableStateOf(PaymentPart.PAYEE) }
    var writing by remember(initial.id) {
        mutableStateOf(initial.pattern.isNotBlank() && paymentPattern(initial.sample, recovered) != initial.pattern)
    }
    var written by remember(initial.id) { mutableStateOf(initial.pattern) }
    var failed by remember(initial.id) { mutableStateOf(false) }
    val pattern = if (writing) written else paymentPattern(sample, marks)
    val problem = remember(pattern, sample, writing, marks) { formatProblem(pattern, sample, writing, marks) }
    val reads =
        remember(pattern, sample, problem) {
            if (problem != null) return@remember null
            val format = PaymentTextFormat(name, Regex(pattern, RegexOption.IGNORE_CASE), emptyList())
            readPaymentText(sample, listOf(format))?.let { read -> describeReadPayment(read) { state.formatCurrency(it) } }
        }
    val scope = rememberCoroutineScope()
    val budgetId = state.selectedBudgetId
    val close = rememberFormDiscardGuard(initial.id, listOf(name, sample, pattern), onDiscard = onClose)
    val done = { changed: Boolean -> if (changed) onClose() else failed = true }
    TandemTaskSheet(visible = true, onDismissRequest = close, onDismissed = {}) {
        SheetCard(
            maxWidth = 560.dp,
            header = { TandemModalHeader(title = stringResource(Res.string.payment_format_title), onClose = close) },
            actions = {
                FormatActions(existing, problem == null, editable = !state.readOnlyMode, onDelete = {
                    scope.launch { done(mobileSession.finishing(budgetId) { mobileSession.planning.deletePaymentFormat(it, initial.id) }) }
                }) {
                    val saved = CustomPaymentFormat(initial.id, name.trim(), pattern, sample)
                    scope.launch { done(mobileSession.finishing(budgetId) { mobileSession.planning.savePaymentFormat(it, saved) }) }
                }
            },
        ) {
            NameAndSampleFields(name, { name = it }, sample) {
                sample = it
                marks = suggestedParts(it)
            }
            if (!writing && sample.isNotBlank()) {
                MessageMarker(sample, marks, selected, onSelect = { selected = it }) { marks = it }
            }
            FormatStatus(problem, reads)
            ToggleRow(
                stringResource(Res.string.payment_format_write_pattern),
                stringResource(Res.string.payment_format_write_pattern_detail),
                writing,
            ) { on ->
                if (on) written = pattern else marks = markedParts(written, sample).ifEmpty { suggestedParts(sample) }
                writing = on
            }
            if (writing) PatternField(written) { written = it }
            if (failed) InlineMessage(stringResource(Res.string.payment_format_change_failed), InlineMessageKind.ERROR)
        }
    }
}

@Composable
private fun NameAndSampleFields(
    name: String,
    onName: (String) -> Unit,
    sample: String,
    onSample: (String) -> Unit,
) {
    TextFieldCard(
        stringResource(Res.string.sync_history_field_name),
        name,
        onName,
        TextFieldOptions(placeholder = stringResource(Res.string.payment_format_name_placeholder)),
    )
    TextFieldCard(
        stringResource(Res.string.payment_format_sample),
        sample,
        onSample,
        TextFieldOptions(placeholder = stringResource(Res.string.payment_format_sample_placeholder), singleLine = false),
    )
}

/** What's wrong with the format, or what it reads from the sample. */
@Composable
private fun FormatStatus(
    problem: UiText?,
    reads: List<UiText>?,
) {
    InlineMessage(
        problem?.resolve()
            ?: stringResource(Res.string.payment_format_reads, reads.orEmpty().map { it.resolve() }.joinToString(" · ")),
        if (problem == null) InlineMessageKind.SUCCESS else InlineMessageKind.INFO,
    )
}

private fun formatProblem(
    pattern: String,
    sample: String,
    writing: Boolean,
    marks: List<MarkedPart>,
): UiText? =
    when {
        sample.isBlank() -> uiText(Res.string.payment_format_paste_to_start)
        !writing && marks.none { it.part == PaymentPart.AMOUNT } -> uiText(Res.string.payment_format_tap_amount)
        else -> paymentFormatProblem(pattern, sample)
    }

/** The labels to pick from, then the message's words to tap; each marked word takes its label's colour. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MessageMarker(
    sample: String,
    marks: List<MarkedPart>,
    selected: PaymentPart,
    onSelect: (PaymentPart) -> Unit,
    onMark: (List<MarkedPart>) -> Unit,
) {
    val palette = tandemPalette
    val words = remember(sample) { messageWords(sample) }
    Column(verticalArrangement = Arrangement.spacedBy(TandemSpacing.small)) {
        Text(stringResource(Res.string.payment_format_tap_label), color = palette.muted, fontSize = TandemTypography.label)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(TandemSpacing.small)) {
            PaymentPart.entries.forEach { part ->
                val marked = marks.firstOrNull { it.part == part }?.let { sample.substring(it.start, it.end) }
                val label = stringResource(part.label)
                MarkChip(
                    if (marked == null) label else stringResource(Res.string.payment_part_marked, label, marked),
                    partColor(part),
                    part == selected,
                ) { onSelect(part) }
            }
        }
        FlowRow(
            Modifier
                .border(1.dp, palette.border, RoundedCornerShape(TandemShapes.control))
                .padding(TandemSpacing.medium),
            horizontalArrangement = Arrangement.spacedBy(TandemSpacing.extraSmall),
        ) {
            words.forEach { word ->
                val part = marks.firstOrNull { word.start >= it.start && word.end <= it.end }?.part
                WordChip(sample.substring(word.start, word.end), part?.let { partColor(it) }) {
                    onMark(markWord(marks, words, selected, word))
                }
            }
        }
    }
}

@Composable
private fun partColor(part: PaymentPart): Color = tandemPalette.categories.let { it[part.ordinal % it.size] }

@Composable
private fun MarkChip(
    text: String,
    color: Color,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(TandemShapes.pill)
    TouchTarget(TouchTargetAction(onClick, Role.RadioButton, selected = selected)) { pressed ->
        Text(
            text,
            Modifier
                .clip(shape)
                .background(if (selected) color.copy(alpha = 0.22f) else Color.Transparent, shape)
                .border(1.dp, color.copy(alpha = if (selected) 0.9f else 0.4f), shape)
                .then(pressed)
                .padding(horizontal = TandemSpacing.medium, vertical = TandemSpacing.extraSmall),
            color = tandemPalette.text,
            fontSize = TandemTypography.label,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
        )
    }
}

@Composable
private fun WordChip(
    text: String,
    color: Color?,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(TandemShapes.small)
    TouchTarget(TouchTargetAction(onClick)) { pressed ->
        Text(
            text,
            Modifier
                .clip(shape)
                .background(color?.copy(alpha = 0.24f) ?: Color.Transparent, shape)
                .then(pressed)
                .padding(horizontal = TandemSpacing.extraSmall, vertical = TandemSpacing.extraSmall),
            color = tandemPalette.text,
            fontSize = TandemTypography.body,
            fontWeight = if (color != null) FontWeight.SemiBold else FontWeight.Normal,
        )
    }
}

@Composable
private fun PatternField(
    value: String,
    onChange: (String) -> Unit,
) {
    TextFieldCard(
        stringResource(Res.string.payment_format_pattern),
        value,
        onChange,
        TextFieldOptions(
            singleLine = false,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None, autoCorrectEnabled = false),
        ),
    )
}

@Composable
private fun FormatActions(
    existing: Boolean,
    complete: Boolean,
    editable: Boolean,
    onDelete: () -> Unit,
    onSave: () -> Unit,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(TandemSpacing.small), verticalAlignment = Alignment.CenterVertically) {
        if (existing) {
            ConfirmedDestructiveButton(
                stringResource(Res.string.payment_format_delete),
                DestructiveConfirmation(
                    stringResource(Res.string.payment_format_delete_title),
                    stringResource(Res.string.payment_format_delete_message),
                    stringResource(Res.string.payment_format_delete_confirm),
                    stringResource(Res.string.payment_format_delete_dismiss),
                ),
                Modifier.weight(1f),
                icon = Lucide.Trash2,
                enabled = editable,
                onConfirm = onDelete,
            )
        }
        TandemActionButton(
            stringResource(Res.string.tap_to_pay_save),
            TandemActionButtonTone.PRIMARY,
            Modifier.weight(1f),
            icon = Lucide.Check,
            enabled = complete && editable,
            onClick = onSave,
        )
    }
}
