package app.tandemforactual.ui.core.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSOperationQueue
import platform.UIKit.UIAccessibilityIsVoiceOverRunning
import platform.UIKit.UIAccessibilityVoiceOverStatusDidChangeNotification

@Composable
internal actual fun screenReaderRunning(): Boolean = IosVoiceOver.running

private object IosVoiceOver {
    var running by mutableStateOf(UIAccessibilityIsVoiceOverRunning())
        private set

    init {
        NSNotificationCenter.defaultCenter.addObserverForName(
            UIAccessibilityVoiceOverStatusDidChangeNotification,
            null,
            NSOperationQueue.mainQueue,
        ) { _ -> running = UIAccessibilityIsVoiceOverRunning() }
    }
}
