package app.tandemforactual.ui.core.platform

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import kotlin.math.roundToLong

/**
 * Whether the keyboard floats after it moves to [keyboardTop]..[keyboardBottom], as an iPad's floating or split keyboard
 * stops short of the window's foot. All values are in screen points. A keyboard leaving the screen keeps [wasFloating],
 * since its inset is already on its way to nothing.
 */
internal fun keyboardFloats(
    wasFloating: Boolean,
    keyboardTop: Double,
    keyboardBottom: Double,
    windowBottom: Double,
    screenHeight: Double,
): Boolean {
    val shown = keyboardBottom > keyboardTop && keyboardTop.roundToLong() < screenHeight.roundToLong()
    return if (shown) keyboardBottom.roundToLong() < minOf(windowBottom, screenHeight).roundToLong() else wasFloating
}

/** Whether the keyboard now floats over the window instead of docking at its foot. */
internal expect fun keyboardFloating(): Boolean

/** A floating keyboard covers no edge of the window, so pages and sheets keep no keyboard inset for it. */
@Composable
internal fun Modifier.ignoringFloatingKeyboard(): Modifier = if (keyboardFloating()) consumeWindowInsets(WindowInsets.ime) else this
