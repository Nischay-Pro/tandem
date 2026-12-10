package app.tandemforactual.ui.core.platform

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.useContents
import platform.CoreGraphics.CGPointMake
import platform.CoreGraphics.CGRectGetMaxY
import platform.CoreGraphics.CGRectGetMinY
import platform.Foundation.NSNotification
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSValue
import platform.UIKit.CGRectValue
import platform.UIKit.UIKeyboardFrameEndUserInfoKey
import platform.UIKit.UIKeyboardWillChangeFrameNotification

internal actual fun keyboardFloating(): Boolean = IosKeyboardFrame.floating

/**
 * Compose takes every keyboard frame as docked, so a floating keyboard's inset runs from its top to the screen's foot.
 * This follows the same frame changes Compose does and tells whether the keyboard floats instead.
 */
@OptIn(ExperimentalForeignApi::class)
private object IosKeyboardFrame {
    var floating by mutableStateOf(false)
        private set

    init {
        NSNotificationCenter.defaultCenter.addObserverForName(UIKeyboardWillChangeFrameNotification, null, null) { note ->
            note?.let { floating = floats(it) }
        }
    }

    private fun floats(note: NSNotification): Boolean {
        val frame = (note.userInfo?.get(UIKeyboardFrameEndUserInfoKey) as? NSValue)?.CGRectValue() ?: return floating
        val window = activeWindow() ?: return floating
        val screen = window.windowScene?.screen ?: return floating
        val windowBottom =
            screen.coordinateSpace
                .convertPoint(
                    point = CGPointMake(0.0, CGRectGetMaxY(window.bounds)),
                    fromCoordinateSpace = window.coordinateSpace,
                ).useContents { y }
        val screenHeight = screen.bounds.useContents { size.height }
        return keyboardFloats(floating, CGRectGetMinY(frame), CGRectGetMaxY(frame), windowBottom, screenHeight)
    }
}
