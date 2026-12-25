package app.tandemforactual.ui.design.templates

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.utf16CodePoint

/** Routes a hardware key to the keypad: digits, either decimal mark, + - x / and =, Backspace, and Enter to finish. */
internal fun handleAmountKeypadKey(
    event: KeyEvent,
    actions: AmountKeypadActions,
    onEdited: () -> Unit = {},
): Boolean {
    if (event.type != KeyEventType.KeyDown || event.hasShortcutModifier()) return false
    return when (event.key) {
        Key.Backspace, Key.Delete -> {
            true.also {
                actions.onDelete()
                onEdited()
            }
        }

        Key.Tab -> {
            tabOn(event, actions)
        }

        Key.Enter, Key.NumPadEnter -> {
            true.also { actions.onDone() }
        }

        else -> {
            typedCharacter(event, actions).also { if (it) onEdited() }
        }
    }
}

private fun tabOn(
    event: KeyEvent,
    actions: AmountKeypadActions,
): Boolean {
    if (event.isShiftPressed) return false
    val moves = actions.hasNext
    actions.onDone()
    return moves
}

private fun typedCharacter(
    event: KeyEvent,
    actions: AmountKeypadActions,
): Boolean {
    val character = event.utf16CodePoint.takeIf { it > 0 }?.toChar() ?: amountKeypadKeyCharacters[event.key]
    return character != null && handleAmountKeypadCharacter(character, actions)
}

/** Ctrl or Cmd with V pastes into the active field and with C copies it. */
internal fun handleClipboardKey(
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

internal fun KeyEvent.hasShortcutModifier(): Boolean = isCtrlPressed || isMetaPressed || isAltPressed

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
    return when (character) {
        '.', ',', '٫' -> actions.onDecimal?.invoke() != null
        '+' -> operatorTyped("+", actions)
        '-', '−' -> operatorTyped("−", actions)
        '*', '×' -> operatorTyped("×", actions)
        '/', '÷' -> operatorTyped("÷", actions)
        '=' -> true.also { actions.onEquals() }
        else -> character.digitToIntOrNull()?.let(actions.onDigit) != null
    }
}

private fun operatorTyped(
    operator: String,
    actions: AmountKeypadActions,
) = true.also { actions.onOperator(operator) }
