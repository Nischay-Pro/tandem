@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.core.platform

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext

@Composable
internal actual fun ShakeListener(
    enabled: Boolean,
    onShake: () -> Unit,
) {
    val context = LocalContext.current
    val shake by rememberUpdatedState(onShake)
    DisposableEffect(context, enabled) {
        val sensors = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val accelerometer = sensors?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        if (!enabled || sensors == null || accelerometer == null) return@DisposableEffect onDispose {}
        val detector = shakeDetector()
        val listener =
            object : SensorEventListener {
                override fun onSensorChanged(event: SensorEvent) {
                    val (x, y, z) = event.values.map { it / SensorManager.GRAVITY_EARTH.toDouble() }
                    if (detector.onReading(x, y, z, event.timestamp / NANOS_PER_MILLI)) shake()
                }

                override fun onAccuracyChanged(
                    sensor: Sensor,
                    accuracy: Int,
                ) = Unit
            }
        sensors.registerListener(listener, accelerometer, SensorManager.SENSOR_DELAY_UI)
        onDispose { sensors.unregisterListener(listener) }
    }
}

private const val NANOS_PER_MILLI = 1_000_000L
