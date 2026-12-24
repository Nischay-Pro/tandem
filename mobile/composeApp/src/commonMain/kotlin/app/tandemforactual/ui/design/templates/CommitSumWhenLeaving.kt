@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.design.templates

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalWindowInfo

/** Works out a sum still waiting on [keypad] when the app is left or the screen goes, so half a sum is never lost. */
@Composable
internal fun CommitSumWhenLeaving(keypad: NumberKeypadState) {
    val focused = LocalWindowInfo.current.isWindowFocused
    LaunchedEffect(focused) { if (!focused) keypad.commit() }
    val current = rememberUpdatedState(keypad)
    DisposableEffect(Unit) { onDispose { current.value.commit() } }
}
