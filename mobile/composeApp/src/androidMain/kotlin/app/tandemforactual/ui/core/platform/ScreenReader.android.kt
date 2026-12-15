package app.tandemforactual.ui.core.platform

import android.view.accessibility.AccessibilityManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext

@Composable
internal actual fun screenReaderRunning(): Boolean {
    val context = LocalContext.current
    val manager: AccessibilityManager? = remember(context) { context.getSystemService(AccessibilityManager::class.java) }
    var running by remember(manager) { mutableStateOf(manager?.isTouchExplorationEnabled == true) }
    DisposableEffect(manager) {
        val listener = AccessibilityManager.TouchExplorationStateChangeListener { running = it }
        manager?.addTouchExplorationStateChangeListener(listener)
        running = manager?.isTouchExplorationEnabled == true
        onDispose { manager?.removeTouchExplorationStateChangeListener(listener) }
    }
    return running
}
