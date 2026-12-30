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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error as semanticsError
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.font.FontWeight
import app.tandemforactual.ui.core.KEYPAD_REFUSAL_SHOWN_MILLIS
import app.tandemforactual.ui.core.format.DecimalSeparators
import app.tandemforactual.ui.core.format.formatPlainNumber
import app.tandemforactual.ui.core.format.plainNumberToRoundedUnits
import app.tandemforactual.ui.core.format.plainNumberToUnits
import app.tandemforactual.ui.core.format.resolve
import app.tandemforactual.ui.core.format.unitsToPlainNumber
import app.tandemforactual.ui.design.feedback.FeedbackMessageOwner
import app.tandemforactual.ui.design.feedback.FieldErrorMessage
import app.tandemforactual.ui.design.sheets.CountOpenLayer
import app.tandemforactual.ui.design.theme.LocalKeypadFold
import app.tandemforactual.ui.design.theme.TandemMotion
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.shortcuts_grid_copy
import app.tandemforactual.ui.generated.resources.shortcuts_grid_paste
import app.tandemforactual.ui.generated.resources.templates_number_empty
import app.tandemforactual.ui.generated.resources.templates_number_optional
import app.tandemforactual.ui.generated.resources.templates_open_number_keypad
import app.tandemforactual.ui.generated.resources.templates_picker_description
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource

/** Brings [requester] into view while the keypad of an active field is opening, then leaves the person's own scrolling alone. */
@Composable
internal fun BringIntoViewWhileOpening(
    keypad: NumberKeypadState,
    active: Boolean,
    requester: BringIntoViewRequester,
) {
    var activatedAt by remember { mutableLongStateOf(-1L) }
    LaunchedEffect(active, keypad.top) {
        if (!active) {
            activatedAt = -1L
        } else {
            val now = withFrameMillis { it }
            if (activatedAt < 0) activatedAt = now
            if (now - activatedAt < TandemMotion.REVEAL_MILLIS * 2) requester.bringIntoView()
        }
    }
}

/**
 * The one number field for every screen and kind. It shows [label] (marked optional when [optional]), the [value] in the
 * budget's number format with its unit, a gray [placeholder] while empty (zero in its own decimals when none is given), and
 * an [error] or [help] line. Tapping it opens [keypad]; Next walks through the screen's fields; a long press offers Paste
 * and Copy. [value] is plain text ("-12.5"); null is empty, not zero. A money field with a [prominentTone] (a transaction
 * type, which sets the colour) is drawn as Add transaction's large amount.
 */
@OptIn(ExperimentalFoundationApi::class)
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
    optional: Boolean = false,
) {
    val title = if (optional) stringResource(Res.string.templates_number_optional, label) else label
    var top by remember { mutableFloatStateOf(0f) }
    var blockHeight by remember { mutableIntStateOf(0) }
    var left by remember { mutableFloatStateOf(0f) }
    val shown = keypad.shown(id, value)?.let { numberDisplay(it, spec, separators) }
    val client = NumberClient(spec, value, separators, onValueChange, { left }) { top }
    SideEffect { keypad.register(id, client) }
    DisposableEffect(id) { onDispose { keypad.unregister(id) } }
    val active = keypad.activeId == id
    val bringIntoView = remember { BringIntoViewRequester() }
    val unit = spec.unit?.let { " $it" }.orEmpty()
    val fieldError = error ?: keypad.message.takeIf { active }?.resolve()
    KeepActiveFieldInView(keypad.top.takeIf { active }, value to fieldError, { top }, { blockHeight }, bringIntoView)
    LaunchedEffect(keypad.refusals, active) {
        if (active && keypad.message != null) {
            delay(KEYPAD_REFUSAL_SHOWN_MILLIS)
            keypad.forgetRefusal()
        }
    }
    val hint = placeholder.ifEmpty { sampleNumber(spec, separators) }
    val spoken = spokenNumber(title, shown?.plus(unit), hint)
    if (prominentTone != null && spec.kind == NumberKind.MONEY) {
        ProminentMoney(
            keypad,
            id,
            title,
            spec,
            value,
            separators,
            prominentTone,
            fieldError,
            modifier
                .bringIntoViewRequester(bringIntoView)
                .onGloballyPositioned {
                    top = it.positionInRoot().y
                    blockHeight = it.size.height
                    left = it.positionInRoot().x
                },
        )
        return
    }
    Column(
        modifier
            .fillMaxWidth()
            .bringIntoViewRequester(bringIntoView)
            .onGloballyPositioned {
                top = it.positionInRoot().y
                blockHeight = it.size.height
                left = it.positionInRoot().x
            },
        verticalArrangement = Arrangement.spacedBy(TandemSpacing.small),
    ) {
        NumberFieldFrame(keypad, id, title, shown?.plus(unit), hint, spoken, fieldError, value)
        FieldErrorMessage(fieldError, owner = FeedbackMessageOwner.Field(id))
        help?.takeIf { fieldError == null }?.let { Text(it, color = tandemPalette.muted, fontSize = TandemTypography.caption) }
    }
}

/** What a screen reader says: [title] with the value, or "Empty" and the [hint], so a hint is never taken for a value. */
@Composable
private fun spokenNumber(
    title: String,
    shown: String?,
    hint: String,
): String {
    val said = shown ?: hint.ifEmpty { null }?.let { stringResource(Res.string.templates_number_empty, it) }
    return said?.let { stringResource(Res.string.templates_picker_description, title, it) } ?: title
}

@Composable
private fun NumberFieldFrame(
    keypad: NumberKeypadState,
    id: String,
    label: String,
    shown: String?,
    placeholder: String,
    spoken: String,
    error: String?,
    value: String?,
) {
    var menu by remember { mutableStateOf(false) }
    val clipboard = rememberTextClipboard()
    val openLabel = stringResource(Res.string.templates_open_number_keypad)
    val active = keypad.activeId == id
    val fold = LocalKeypadFold.current
    val open = {
        fold.unfold()
        keypad.open(id)
    }
    FieldFrame(
        label,
        modifier =
            Modifier
                .closesKeypadOnEscape(keypad)
                .combinedClickable(onLongClick = { menu = true }, onClickLabel = openLabel, onClick = open)
                .clearAndSetSemantics {
                    contentDescription = spoken
                    role = Role.Button
                    selected = active
                    onClick(openLabel) {
                        open()
                        true
                    }
                    error?.let { semanticsError(it) }
                },
        focused = active,
    ) {
        NumberText(shown, placeholder)
        PasteCopyMenu(menu, { menu = false }, { clipboard.read()?.let { keypad.paste(id, it) } }, value, clipboard.write)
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
    onCopy: (String) -> Unit,
) {
    DropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
        CountOpenLayer()
        DropdownMenuItem(onClick = {
            onDismiss()
            onPaste()
        }) { Text(stringResource(Res.string.shortcuts_grid_paste)) }
        DropdownMenuItem(onClick = {
            onDismiss()
            value?.let(onCopy)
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
    val exact = value?.plainNumberToUnits(digits)
    val units = exact ?: value?.plainNumberToRoundedUnits(digits) ?: 0L
    val active = keypad.activeId == id
    val fold = LocalKeypadFold.current
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(TandemSpacing.small)) {
        FieldLabel(label)
        TransactionAmountField(
            amount = if (value != null && exact == null) value.formatPlainNumber(separators, spec.grouped) else format(units),
            amountMinorUnits = units,
            transactionType = tone,
            showCursor = active,
            fractionDigits = digits,
            onShowKeypad = {
                fold.unfold()
                keypad.open(id)
            },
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

/** What an empty field shows in gray: zero with the currency's own decimals, or 0 for a rate; a whole number has none. */
internal fun sampleNumber(
    spec: NumberFieldSpec,
    separators: DecimalSeparators,
): String = if (spec.kind == NumberKind.WHOLE) "" else numberDisplay("0", spec, separators)

/** A value as a field shows it: money padded to the currency's decimals, anything else as typed, in the budget's format. */
internal fun numberDisplay(
    text: String,
    spec: NumberFieldSpec,
    separators: DecimalSeparators,
): String {
    val units = text.takeIf { spec.kind == NumberKind.MONEY }?.plainNumberToUnits(spec.fractionDigits)
    val number =
        if (units != null) {
            moneyDisplay(units, spec.fractionDigits, separators, spec.grouped)
        } else {
            text.formatPlainNumber(separators, spec.grouped)
        }
    val prefix = spec.prefix ?: return number
    return if (number.startsWith("-")) "-$prefix${number.removePrefix("-")}" else "$prefix$number"
}
