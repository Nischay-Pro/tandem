@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.design.templates

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.material.DropdownMenu
import androidx.compose.material.DropdownMenuItem
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error as semanticsError
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import app.tandemforactual.ui.core.format.DecimalSeparators
import app.tandemforactual.ui.core.format.formatPlainNumber
import app.tandemforactual.ui.core.format.plainNumberToUnits
import app.tandemforactual.ui.core.format.resolve
import app.tandemforactual.ui.core.format.unitsToPlainNumber
import app.tandemforactual.ui.design.feedback.FeedbackMessageOwner
import app.tandemforactual.ui.design.feedback.FieldErrorMessage
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.shortcuts_grid_copy
import app.tandemforactual.ui.generated.resources.shortcuts_grid_paste
import app.tandemforactual.ui.generated.resources.templates_picker_description
import org.jetbrains.compose.resources.stringResource

/**
 * The one number field for every screen and kind. It shows [label], the [value] in the budget's number format with its
 * unit, a [placeholder] while empty, and an [error] or [help] line. Tapping it opens [keypad]; Next walks through the
 * screen's fields; a long press offers Paste and Copy. [value] is plain text ("-12.5"); null is empty, not zero. A money
 * field with a [prominentTone] (a transaction type, which sets the colour) is drawn as Add transaction's large amount.
 */
@OptIn(ExperimentalFoundationApi::class)
@Suppress("DEPRECATION")
@Composable
internal fun NumberField(
    keypad: NumberKeypadState,
    id: String,
    label: String,
    spec: NumberFieldSpec,
    value: String?,
    onValueChange: (String?) -> Unit,
    separators: DecimalSeparators,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    error: String? = null,
    help: String? = null,
    prominentTone: String? = null,
) {
    var top by remember { mutableFloatStateOf(0f) }
    val shown = value?.formatPlainNumber(separators, spec.grouped)
    val client = NumberClient(spec, value, separators, onValueChange) { top }
    SideEffect { keypad.register(id, client) }
    DisposableEffect(id) { onDispose { keypad.unregister(id) } }
    val active = keypad.activeId == id
    val bringIntoView = remember { BringIntoViewRequester() }
    LaunchedEffect(active) { if (active) bringIntoView.bringIntoView() }
    var menu by remember { mutableStateOf(false) }
    val clipboard = LocalClipboardManager.current
    val unit = spec.unit?.let { " $it" }.orEmpty()
    val fieldError = error ?: keypad.message.takeIf { active }?.resolve()
    val spoken = stringResource(Res.string.templates_picker_description, label, (shown ?: placeholder) + unit)
    if (prominentTone != null && spec.kind == NumberKind.MONEY) {
        ProminentMoney(
            keypad,
            id,
            label,
            spec,
            value,
            separators,
            prominentTone,
            fieldError,
            modifier.bringIntoViewRequester(bringIntoView),
        )
        return
    }
    Column(
        modifier
            .fillMaxWidth()
            .bringIntoViewRequester(bringIntoView)
            .onGloballyPositioned { top = it.positionInRoot().y },
        verticalArrangement = Arrangement.spacedBy(TandemSpacing.small),
    ) {
        FieldFrame(
            label,
            modifier =
                Modifier
                    .combinedClickable(onLongClick = { menu = true }, onClick = { keypad.open(id) })
                    .clearAndSetSemantics {
                        contentDescription = spoken
                        role = Role.Button
                        fieldError?.let { semanticsError(it) }
                    },
            focused = active,
        ) {
            NumberText(shown?.plus(unit), placeholder)
            PasteCopyMenu(
                menu,
                { menu = false },
                { clipboard.getText()?.text?.let { keypad.paste(id, it) } },
                value,
            ) { clipboard.setText(it) }
        }
        FieldErrorMessage(fieldError, owner = FeedbackMessageOwner.Field(id))
        help?.takeIf { fieldError == null }?.let { Text(it, color = tandemPalette.muted, fontSize = TandemTypography.caption) }
    }
}

@Composable
private fun NumberText(
    shown: String?,
    placeholder: String,
) {
    Text(
        shown ?: placeholder,
        color = if (shown == null) tandemPalette.muted else tandemPalette.text,
        fontSize = TandemTypography.action,
        fontWeight = FontWeight.Medium,
    )
}

@Composable
private fun PasteCopyMenu(
    expanded: Boolean,
    onDismiss: () -> Unit,
    onPaste: () -> Unit,
    value: String?,
    onCopy: (AnnotatedString) -> Unit,
) {
    DropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
        DropdownMenuItem(onClick = {
            onDismiss()
            onPaste()
        }) { Text(stringResource(Res.string.shortcuts_grid_paste)) }
        DropdownMenuItem(onClick = {
            onDismiss()
            value?.let { onCopy(AnnotatedString(it)) }
        }) { Text(stringResource(Res.string.shortcuts_grid_copy)) }
    }
}

@Composable
private fun ProminentMoney(
    keypad: NumberKeypadState,
    id: String,
    label: String,
    spec: NumberFieldSpec,
    value: String?,
    separators: DecimalSeparators,
    tone: String,
    error: String?,
    modifier: Modifier,
) {
    val digits = spec.fractionDigits
    val format = { units: Long -> moneyDisplay(units, digits, separators, spec.grouped) }
    val units = value?.plainNumberToUnits(digits) ?: 0L
    val active = keypad.activeId == id
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(TandemSpacing.small)) {
        FieldLabel(label)
        TransactionAmountField(
            amount = format(units),
            amountMinorUnits = units,
            transactionType = tone,
            showCursor = active,
            fractionDigits = digits,
            onShowKeypad = { keypad.open(id) },
            selected = active && keypad.money.amountSelected,
            expression = keypad.money.takeIf { active }?.pendingExpression(digits, format),
            errorMessage = error,
        )
        FieldErrorMessage(error, owner = FeedbackMessageOwner.Field(id))
    }
}

/** [units] of 10^-[digits] shown with every decimal, such as 1250 at two decimals as "12.50", in the budget's number format. */
internal fun moneyDisplay(
    units: Long,
    digits: Int,
    separators: DecimalSeparators,
    grouped: Boolean = true,
): String {
    val plain = unitsToPlainNumber(units, digits)
    val padded = if (digits > 0) plain.padFraction(digits) else plain
    return padded.formatPlainNumber(separators, grouped)
}

private fun String.padFraction(digits: Int): String {
    val fraction = if ('.' in this) substringAfter('.') else ""
    return if ('.' in this) "$this${"0".repeat(digits - fraction.length)}" else "$this.${"0".repeat(digits)}"
}
