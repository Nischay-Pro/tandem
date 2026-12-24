@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.design.templates

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusTarget
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.utf16CodePoint
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.core.AMOUNT_KEYPAD_TAG
import app.tandemforactual.ui.design.buttons.MIN_TOUCH_TARGET
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.templates_calculate
import app.tandemforactual.ui.generated.resources.templates_change_sign
import app.tandemforactual.ui.generated.resources.templates_clear_amount
import app.tandemforactual.ui.generated.resources.templates_decimal_separator
import app.tandemforactual.ui.generated.resources.templates_delete_digit
import app.tandemforactual.ui.generated.resources.templates_divide
import app.tandemforactual.ui.generated.resources.templates_finish_amount
import app.tandemforactual.ui.generated.resources.templates_minus
import app.tandemforactual.ui.generated.resources.templates_multiply
import app.tandemforactual.ui.generated.resources.templates_next_field
import app.tandemforactual.ui.generated.resources.templates_plus
import com.composables.icons.lucide.ArrowRight
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.Lucide
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun AmountKeypad(
    actions: AmountKeypadActions,
    modifier: Modifier = Modifier,
    height: Dp? = null,
    decimalSeparator: Char = '.',
    onPaste: (() -> Unit)? = null,
    onCopy: (() -> Unit)? = null,
) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(focus) { runCatching { focus.requestFocus() } }
    Surface(
        modifier =
            modifier
                .fillMaxWidth()
                .then(if (height != null) Modifier.height(height) else Modifier)
                .testTag(AMOUNT_KEYPAD_TAG)
                .focusRequester(focus)
                .onKeyEvent { handleClipboardKey(it, onPaste, onCopy) || handleAmountKeypadKey(it, actions) }
                .focusTarget(),
        color = tandemPalette.surface,
    ) {
        BoxWithConstraints(if (height != null) Modifier.fillMaxSize() else Modifier.fillMaxWidth()) {
            val sidePadding =
                ((maxWidth - KEYPAD_NARROW_WIDTH) / 4 + TandemSpacing.small).coerceIn(TandemSpacing.small, TandemSpacing.large)
            val rows =
                keypadLayoutFor(
                    maxWidth - sidePadding * 2,
                    hasDecimal = actions.onDecimal != null,
                    calculator = actions.calculates,
                    signed = actions.onSign != null,
                )
            val endPadding =
                if (height == null) {
                    TandemSpacing.xxSmall
                } else {
                    ((maxHeight - MIN_TOUCH_TARGET * rows.size) / 2).coerceIn(TandemSpacing.xxSmall, TandemSpacing.medium)
                }
            val rowHeight = maxOf(MIN_TOUCH_TARGET, ((height?.let { maxHeight } ?: AMOUNT_KEYPAD_HEIGHT) - endPadding * 2) / rows.size)
            val scrolls = height != null || constraints.hasBoundedHeight
            Column(
                (if (height != null) Modifier.fillMaxSize() else Modifier.fillMaxWidth())
                    .then(if (scrolls) Modifier.verticalScroll(rememberScrollState()) else Modifier)
                    .padding(horizontal = sidePadding, vertical = endPadding),
            ) {
                rows.forEach { row ->
                    Row(Modifier.fillMaxWidth().height(rowHeight)) {
                        row.forEach { cell -> AmountKeypadCell(cell, actions, decimalSeparator) }
                    }
                }
            }
        }
    }
}

private val KEYPAD_NARROW_WIDTH = 280.dp
private const val DELETE_KEY = "⌫"
private const val DECIMAL_KEY = "."
private const val DONE_KEY = "done"
private const val SIGN_KEY = "±"
private val keypadOperators = listOf("÷", "×", "−", "+")

/**
 * The keypad's grids, widest first: six columns when each keeps full touch size, otherwise five, otherwise four. A key
 * named twice in a row spans both cells, so every grid is full with no gaps.
 */
private val keypadLayouts =
    listOf(
        listOf(
            listOf("7", "8", "9", "÷", "×", DELETE_KEY),
            listOf("4", "5", "6", "−", "+", "="),
            listOf("1", "2", "3", "0", DECIMAL_KEY, DONE_KEY),
        ),
        listOf(
            listOf("7", "8", "9", "÷", "×"),
            listOf("4", "5", "6", "−", "+"),
            listOf("1", "2", "3", "=", "="),
            listOf(DECIMAL_KEY, "0", DELETE_KEY, DONE_KEY, DONE_KEY),
        ),
        listOf(
            listOf("7", "8", "9", "÷"),
            listOf("4", "5", "6", "×"),
            listOf("1", "2", "3", "−"),
            listOf(DECIMAL_KEY, "0", DELETE_KEY, "+"),
            listOf("=", "=", DONE_KEY, DONE_KEY),
        ),
    )

/** The plain number pad, with no sum keys: three columns at every width. */
private val plainKeypadLayout =
    listOf(
        listOf("7", "8", "9"),
        listOf("4", "5", "6"),
        listOf("1", "2", "3"),
        listOf(DECIMAL_KEY, "0", DELETE_KEY),
        listOf(DONE_KEY, DONE_KEY, DONE_KEY),
    )

private val signedKeypadLayout = plainKeypadLayout.dropLast(1) + listOf(listOf(SIGN_KEY, DONE_KEY, DONE_KEY))

/** One key on the grid and how many cells it spans. */
internal data class KeypadCell(
    val key: String,
    val span: Int,
)

/**
 * The grid for [width]: the widest whose columns keep full touch size. Without a decimal key, 0 takes its cell, so no
 * gap is left.
 */
internal fun keypadLayoutFor(
    width: Dp,
    hasDecimal: Boolean = true,
    calculator: Boolean = true,
    signed: Boolean = false,
): List<List<KeypadCell>> {
    val layout =
        when {
            calculator -> keypadLayouts.firstOrNull { width / it.first().size >= MIN_TOUCH_TARGET } ?: keypadLayouts.last()
            signed -> signedKeypadLayout
            else -> plainKeypadLayout
        }
    return layout.map { row ->
        val keys = if (hasDecimal) row else row.withoutDecimalKey()
        keys.fold(emptyList<KeypadCell>()) { cells, key ->
            val last = cells.lastOrNull()
            if (last != null && last.key == key) cells.dropLast(1) + last.copy(span = last.span + 1) else cells + KeypadCell(key, 1)
        }
    }
}

/** The row with the decimal key's cell given to 0, which sits beside it in every grid. */
private fun List<String>.withoutDecimalKey(): List<String> = map { key -> if (key == DECIMAL_KEY) "0" else key }

@Composable
private fun RowScope.AmountKeypadCell(
    cell: KeypadCell,
    actions: AmountKeypadActions,
    decimalSeparator: Char,
) {
    val key = cell.key
    val modifier = Modifier.weight(cell.span.toFloat())
    val digit = key.singleOrNull()?.digitToIntOrNull()
    when {
        digit != null -> {
            AmountPadKey(key, modifier) { actions.onDigit(digit) }
        }

        key in keypadOperators -> {
            AmountPadKey(key, modifier, AmountPadKeyStyle.OPERATOR, operatorName(key)) { actions.onOperator(key) }
        }

        key == DELETE_KEY -> {
            DeleteKey(actions, modifier)
        }

        key == DONE_KEY -> {
            DoneKey(actions, modifier)
        }

        key == SIGN_KEY -> {
            AmountPadKey(
                key,
                modifier,
                accessibilityLabel = stringResource(Res.string.templates_change_sign),
                onClick =
                    actions.onSign ?: {},
            )
        }

        key == DECIMAL_KEY -> {
            val label = stringResource(Res.string.templates_decimal_separator)
            AmountPadKey(decimalSeparator.toString(), modifier, accessibilityLabel = label, onClick = actions.onDecimal ?: {})
        }

        else -> {
            AmountPadKey(
                key,
                modifier,
                AmountPadKeyStyle.EQUALS,
                stringResource(Res.string.templates_calculate),
                onClick = actions.onEquals,
            )
        }
    }
}

/** What a screen reader calls an operator key, which a symbol alone leaves unsaid or misread. */
@Composable
private fun operatorName(key: String): String =
    stringResource(
        when (key) {
            "÷" -> Res.string.templates_divide
            "×" -> Res.string.templates_multiply
            "−" -> Res.string.templates_minus
            else -> Res.string.templates_plus
        },
    )

@Composable
private fun DeleteKey(
    actions: AmountKeypadActions,
    modifier: Modifier,
) {
    AmountPadKey(
        DELETE_KEY,
        modifier,
        accessibilityLabel = stringResource(Res.string.templates_delete_digit),
        onLongClick = actions.onClear,
        onLongClickLabel = stringResource(Res.string.templates_clear_amount),
        onClick = actions.onDelete,
    )
}

/** Done is a tick, so it fits its key at any text size; its label is read out. */
@Composable
private fun DoneKey(
    actions: AmountKeypadActions,
    modifier: Modifier,
) {
    val label = stringResource(if (actions.hasNext) Res.string.templates_next_field else Res.string.templates_finish_amount)
    AmountPadKey(
        label,
        modifier,
        AmountPadKeyStyle.DONE,
        label,
        icon = if (actions.hasNext) Lucide.ArrowRight else Lucide.Check,
        onClick = actions.onDone,
    )
}

/** Routes a hardware key to the keypad: digits, either decimal mark, + − × ÷ and =, Backspace, and Enter to finish. */
internal fun handleAmountKeypadKey(
    event: KeyEvent,
    actions: AmountKeypadActions,
): Boolean {
    if (event.type != KeyEventType.KeyDown || event.hasShortcutModifier()) return false
    when (event.key) {
        Key.Backspace, Key.Delete -> {
            actions.onDelete()
        }

        Key.Enter, Key.NumPadEnter -> {
            actions.onDone()
        }

        else -> {
            val character = event.utf16CodePoint.takeIf { it > 0 }?.toChar() ?: amountKeypadKeyCharacters[event.key]
            return character != null && handleAmountKeypadCharacter(character, actions)
        }
    }
    return true
}

/** Ctrl or Cmd with V pastes into the active field and with C copies it. */
private fun handleClipboardKey(
    event: KeyEvent,
    onPaste: (() -> Unit)?,
    onCopy: (() -> Unit)?,
): Boolean {
    if (event.type != KeyEventType.KeyDown || !(event.isCtrlPressed || event.isMetaPressed)) return false
    val action =
        if (event.key == Key.V) {
            onPaste
        } else if (event.key == Key.C) {
            onCopy
        } else {
            null
        }
    action?.invoke()
    return action != null
}

private fun KeyEvent.hasShortcutModifier(): Boolean = isCtrlPressed || isMetaPressed || isAltPressed

private val amountKeypadKeyCharacters: Map<Key, Char> =
    listOf(Key.Zero, Key.One, Key.Two, Key.Three, Key.Four, Key.Five, Key.Six, Key.Seven, Key.Eight, Key.Nine)
        .mapIndexed { digit, key -> key to '0' + digit }
        .toMap() +
        listOf(
            Key.NumPad0,
            Key.NumPad1,
            Key.NumPad2,
            Key.NumPad3,
            Key.NumPad4,
            Key.NumPad5,
            Key.NumPad6,
            Key.NumPad7,
            Key.NumPad8,
            Key.NumPad9,
        ).mapIndexed { digit, key -> key to '0' + digit }
            .toMap() +
        mapOf(
            Key.Period to '.',
            Key.Comma to ',',
            Key.NumPadDot to '.',
            Key.NumPadComma to ',',
            Key.Plus to '+',
            Key.NumPadAdd to '+',
            Key.Minus to '-',
            Key.NumPadSubtract to '-',
            Key.NumPadMultiply to '*',
            Key.Slash to '/',
            Key.NumPadDivide to '/',
            Key.Equals to '=',
            Key.NumPadEquals to '=',
        )

internal fun handleAmountKeypadCharacter(
    character: Char,
    actions: AmountKeypadActions,
): Boolean {
    if (!actions.calculates && character in "-−") return actions.onSign?.invoke() != null
    if (!actions.calculates && character in "+*×/÷=") return false
    when (character) {
        in '0'..'9' -> actions.onDigit(character - '0')
        '.', ',' -> actions.onDecimal?.invoke() ?: return false
        '+' -> actions.onOperator("+")
        '-', '−' -> actions.onOperator("−")
        '*', '×' -> actions.onOperator("×")
        '/', '÷' -> actions.onOperator("÷")
        '=' -> actions.onEquals()
        else -> return false
    }
    return true
}
