package app.tandemforactual.ui.design.templates

import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type

/** Esc closes an open number keypad and nothing else, so the form behind it stays. */
internal fun Modifier.closesKeypadOnEscape(keypad: NumberKeypadState): Modifier =
    onKeyEvent { event ->
        val closes = event.type == KeyEventType.KeyDown && event.key == Key.Escape && keypad.activeId != null
        if (closes) keypad.close()
        closes
    }
