@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.design.templates

import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import app.tandemforactual.ui.generated.resources.templates_clear_amount
import app.tandemforactual.ui.generated.resources.templates_decimal_separator
import app.tandemforactual.ui.generated.resources.templates_delete_digit
import app.tandemforactual.ui.generated.resources.templates_finish_amount
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.Lucide
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun TransactionAmountKeypad(
    actions: AmountKeypadActions,
    modifier: Modifier = Modifier,
    height: Dp = AMOUNT_KEYPAD_HEIGHT,
    decimalSeparator: Char = '.',
) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(focus) { runCatching { focus.requestFocus() } }
    Surface(
        modifier =
            modifier
                .fillMaxWidth()
                .height(height)
                .testTag(AMOUNT_KEYPAD_TAG)
                .focusRequester(focus)
                .onKeyEvent { handleAmountKeypadKey(it, actions) }
                .focusable(),
        color = tandemPalette.surface,
    ) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val sidePadding =
                ((maxWidth - KEYPAD_NARROW_WIDTH) / 4 + TandemSpacing.small).coerceIn(TandemSpacing.small, TandemSpacing.large)
            val rows = keypadLayoutFor(maxWidth - sidePadding * 2)
            val endPadding = ((maxHeight - MIN_TOUCH_TARGET * rows.size) / 2).coerceIn(TandemSpacing.xxSmall, TandemSpacing.medium)
            val rowHeight = maxOf(MIN_TOUCH_TARGET, (maxHeight - endPadding * 2) / rows.size)
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = sidePadding, vertical = endPadding),
            ) {
                rows.forEach { row ->
                    Row(Modifier.fillMaxWidth().height(rowHeight)) {
                        row.forEach { key -> AmountKeypadCell(key, actions, decimalSeparator) }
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
private val keypadOperators = listOf("÷", "×", "−", "+")

/** Every key the same size: six columns when they fit at full touch size, otherwise five, otherwise four. */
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
            listOf("1", "2", "3", null, "="),
            listOf(DECIMAL_KEY, "0", DELETE_KEY, null, DONE_KEY),
        ),
        listOf(
            listOf("÷", "×", "−", "+"),
            listOf("7", "8", "9", DELETE_KEY),
            listOf("4", "5", "6", "="),
            listOf("1", "2", "3", DONE_KEY),
            listOf(DECIMAL_KEY, "0", null, null),
        ),
    )

internal fun keypadLayoutFor(width: Dp): List<List<String?>> =
    keypadLayouts.firstOrNull { width / it.first().size >= MIN_TOUCH_TARGET } ?: keypadLayouts.last()

@Composable
private fun RowScope.AmountKeypadCell(
    key: String?,
    actions: AmountKeypadActions,
    decimalSeparator: Char,
) {
    val onDecimal = actions.onDecimal
    val digit = key?.singleOrNull()?.digitToIntOrNull()
    when {
        key == null -> {
            Spacer(Modifier.weight(1f).fillMaxHeight())
        }

        digit != null -> {
            AmountPadKey(key, Modifier.weight(1f)) { actions.onDigit(digit) }
        }

        key in keypadOperators -> {
            AmountPadKey(key, Modifier.weight(1f), AmountPadKeyStyle.OPERATOR) { actions.onOperator(key) }
        }

        key == DELETE_KEY -> {
            DeleteKey(actions)
        }

        key == DONE_KEY -> {
            DoneKey(actions)
        }

        key == DECIMAL_KEY -> {
            DecimalKey(onDecimal, decimalSeparator)
        }

        else -> {
            AmountPadKey(
                key,
                Modifier.weight(1f),
                AmountPadKeyStyle.EQUALS,
                stringResource(Res.string.templates_calculate),
                onClick = actions.onEquals,
            )
        }
    }
}

@Composable
private fun RowScope.DeleteKey(actions: AmountKeypadActions) {
    AmountPadKey(
        DELETE_KEY,
        Modifier.weight(1f),
        accessibilityLabel = stringResource(Res.string.templates_delete_digit),
        onLongClick = actions.onClear,
        onLongClickLabel = stringResource(Res.string.templates_clear_amount),
        onClick = actions.onDelete,
    )
}

/** The decimal separator, or an empty cell of the same size when the currency has no fraction. */
@Composable
private fun RowScope.DecimalKey(
    onDecimal: (() -> Unit)?,
    decimalSeparator: Char,
) {
    if (onDecimal == null) {
        Spacer(Modifier.weight(1f).fillMaxHeight())
        return
    }
    AmountPadKey(
        decimalSeparator.toString(),
        Modifier.weight(1f),
        accessibilityLabel = stringResource(Res.string.templates_decimal_separator),
        onClick = onDecimal,
    )
}

/** Done is a tick, so it fits its key at any text size; its label is read out. */
@Composable
private fun RowScope.DoneKey(actions: AmountKeypadActions) {
    val label = stringResource(Res.string.templates_finish_amount)
    AmountPadKey(label, Modifier.weight(1f), AmountPadKeyStyle.DONE, label, icon = Lucide.Check, onClick = actions.onDone)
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

private fun handleAmountKeypadCharacter(
    character: Char,
    actions: AmountKeypadActions,
): Boolean {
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
