@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.design.templates

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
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
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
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
import com.composables.icons.lucide.ChevronDown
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
            val cells = keypadGrid(hasDecimal = actions.onDecimal != null, calculator = actions.calculates, signed = actions.onSign != null)
            val endPadding =
                if (height == null) {
                    TandemSpacing.xxSmall
                } else {
                    ((maxHeight - MIN_TOUCH_TARGET * KEYPAD_ROWS) / 2).coerceIn(TandemSpacing.xxSmall, TandemSpacing.medium)
                }
            val rowHeight = maxOf(MIN_TOUCH_TARGET, ((height?.let { maxHeight } ?: AMOUNT_KEYPAD_HEIGHT) - endPadding * 2) / KEYPAD_ROWS)
            val scrolls = height != null || constraints.hasBoundedHeight
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                KeypadGrid(
                    cells,
                    rowHeight,
                    (if (height != null) Modifier.fillMaxSize() else Modifier.fillMaxWidth())
                        .then(if (scrolls) Modifier.verticalScroll(rememberScrollState()) else Modifier)
                        .padding(horizontal = sidePadding, vertical = endPadding),
                ) { cell -> AmountKeypadCell(cell, actions, decimalSeparator) }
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

/** One key on the grid: where its top left cell is and how many rows and columns it spans. */
internal data class KeypadCell(
    val key: String,
    val row: Int,
    val column: Int,
    val rows: Int = 1,
    val columns: Int = 1,
)

internal const val KEYPAD_COLUMNS = 5
internal const val KEYPAD_ROWS = 4

/**
 * The one grid of every number keypad, five columns by four rows, in reading order. The digits are always in the same
 * place. 0 spans the two columns left of the decimal key, or three without one. The keys on the right depend on the
 * field: sums, a sign, or only delete and done, each filling the cells it takes.
 */
internal fun keypadGrid(
    hasDecimal: Boolean = true,
    calculator: Boolean = true,
    signed: Boolean = false,
): List<KeypadCell> {
    val digits = listOf("7", "8", "9", "4", "5", "6", "1", "2", "3").mapIndexed { index, key -> KeypadCell(key, index / 3, index % 3) }
    val zero = KeypadCell("0", 3, 0, columns = if (hasDecimal) 2 else 3)
    val decimal = if (hasDecimal) listOf(KeypadCell(DECIMAL_KEY, 3, 2)) else emptyList()
    val right =
        when {
            calculator -> {
                listOf(
                    KeypadCell("÷", 0, 3),
                    KeypadCell(DELETE_KEY, 0, 4),
                    KeypadCell("×", 1, 3),
                    KeypadCell("=", 1, 4),
                    KeypadCell("−", 2, 3),
                    KeypadCell(DONE_KEY, 2, 4, rows = 2),
                    KeypadCell("+", 3, 3),
                )
            }

            signed -> {
                listOf(KeypadCell(DELETE_KEY, 0, 3, columns = 2), KeypadCell(SIGN_KEY, 1, 3, columns = 2), KeypadCell(DONE_KEY, 2, 3, 2, 2))
            }

            else -> {
                listOf(KeypadCell(DELETE_KEY, 0, 3, columns = 2), KeypadCell(DONE_KEY, 1, 3, 3, 2))
            }
        }
    return (digits + zero + decimal + right).sortedWith(compareBy({ it.row }, { it.column }))
}

/** Places each of [cells] on the grid, in the order the cells are given, so a screen reader reads them across and down. */
@Composable
private fun KeypadGrid(
    cells: List<KeypadCell>,
    rowHeight: Dp,
    modifier: Modifier,
    key: @Composable (KeypadCell) -> Unit,
) {
    Layout(content = { cells.forEach { key(it) } }, modifier = modifier) { measurables, constraints ->
        val width = constraints.maxWidth
        val rowPx = rowHeight.roundToPx()
        layout(width, rowPx * KEYPAD_ROWS) {
            measurables.forEachIndexed { index, measurable ->
                val cell = cells[index]
                val left = cell.column * width / KEYPAD_COLUMNS
                val right = (cell.column + cell.columns) * width / KEYPAD_COLUMNS
                measurable.measure(Constraints.fixed(right - left, cell.rows * rowPx)).place(left, cell.row * rowPx)
            }
        }
    }
}

@Composable
private fun AmountKeypadCell(
    cell: KeypadCell,
    actions: AmountKeypadActions,
    decimalSeparator: Char,
) {
    val key = cell.key
    val modifier = Modifier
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

/** Done is an arrow, so it fits its key at any text size; its label is read out. */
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
        icon = if (actions.hasNext) Lucide.ArrowRight else Lucide.ChevronDown,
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
