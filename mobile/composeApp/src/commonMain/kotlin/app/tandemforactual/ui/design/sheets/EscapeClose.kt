package app.tandemforactual.ui.design.sheets

import androidx.compose.foundation.focusable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type

/**
 * Esc asks a dialog to close, as Back does, wherever focus sits inside it. The dialog takes focus when nothing in it has,
 * so a hardware keyboard works before any field is touched, and stops being a Tab stop once focus is on something inside.
 */
internal fun Modifier.closesOnEscape(onClose: () -> Unit): Modifier =
    composed {
        val close by rememberUpdatedState(onClose)
        val focusRequester = remember { FocusRequester() }
        val hasFocus = remember { mutableStateOf(false) }
        val inChild = remember { mutableStateOf(false) }
        LaunchedEffect(hasFocus.value) {
            withFrameNanos {}
            if (!hasFocus.value) focusRequester.requestFocus()
        }
        onPreviewKeyEvent { event ->
            val escape = event.type == KeyEventType.KeyDown && event.key == Key.Escape
            if (escape) close()
            escape
        }.onFocusChanged {
            hasFocus.value = it.hasFocus
            inChild.value = it.hasFocus && !it.isFocused
        }.focusProperties { canFocus = !inChild.value }
            .focusRequester(focusRequester)
            .focusable()
    }
