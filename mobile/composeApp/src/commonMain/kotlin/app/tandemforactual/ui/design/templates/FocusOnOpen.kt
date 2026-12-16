@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.design.templates

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import kotlinx.coroutines.delay

/**
 * Focuses the field behind [focusRequester] once whatever opened it has settled for [settleMillis], or on the first
 * frame when that is 0, then raises the keyboard, so typing straight away goes into it. Runs again when [key] changes,
 * and not at all unless [enabled].
 */
@Composable
internal fun FocusOnOpen(
    focusRequester: FocusRequester,
    settleMillis: Long,
    enabled: Boolean,
    key: Any,
) {
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(enabled, key) {
        if (enabled) {
            if (settleMillis > 0) delay(settleMillis + KEYBOARD_FOCUS_SETTLE_MILLIS) else withFrameNanos {}
            focusRequester.requestFocus()
            delay(KEYBOARD_FOCUS_SETTLE_MILLIS)
            keyboard?.show()
        }
    }
}

private const val KEYBOARD_FOCUS_SETTLE_MILLIS = 40L
