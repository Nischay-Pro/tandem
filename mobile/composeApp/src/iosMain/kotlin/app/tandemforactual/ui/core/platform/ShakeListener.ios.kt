@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.core.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import app.tandemforactual.ui.core.format.ClockUnits.MILLIS_PER_SECOND
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.useContents
import platform.CoreMotion.CMMotionManager
import platform.Foundation.NSOperationQueue

@OptIn(ExperimentalForeignApi::class)
@Composable
internal actual fun ShakeListener(
    enabled: Boolean,
    onShake: () -> Unit,
) {
    val shake by rememberUpdatedState(onShake)
    DisposableEffect(enabled) {
        val motion = CMMotionManager()
        if (!enabled || !motion.accelerometerAvailable) return@DisposableEffect onDispose {}
        val detector = shakeDetector()
        motion.accelerometerUpdateInterval = UPDATE_SECONDS
        motion.startAccelerometerUpdatesToQueue(NSOperationQueue.mainQueue) { data, _ ->
            val millis = ((data?.timestamp ?: 0.0) * MILLIS_PER_SECOND).toLong()
            val shaken = data?.acceleration?.useContents { detector.onReading(x, y, z, millis) } ?: false
            if (shaken) shake()
        }
        onDispose { motion.stopAccelerometerUpdates() }
    }
}

private const val UPDATE_SECONDS = 0.02
