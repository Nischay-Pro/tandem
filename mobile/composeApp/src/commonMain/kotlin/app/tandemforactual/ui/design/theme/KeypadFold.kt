package app.tandemforactual.ui.design.theme

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf

/** Whether the on-screen keypad has folded away because keys were typed on a real keyboard, until the next touch on a number field. */
@Stable
internal class KeypadFold {
    var folded by mutableStateOf(false)
        private set

    fun fold() {
        folded = true
    }

    fun unfold() {
        folded = false
    }
}

internal val LocalKeypadFold = staticCompositionLocalOf { KeypadFold() }
