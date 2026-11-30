@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.core.platform

import androidx.compose.runtime.Composable
import kotlin.math.sqrt

/**
 * Turns accelerometer readings in g into shakes: [peaks] jolts above [thresholdG] within [windowMillis], then quiet
 * for [cooldownMillis] so one shake never toggles twice.
 */
internal class ShakeDetector(
    private val thresholdG: Double,
    private val peaks: Int,
    private val windowMillis: Long,
    private val cooldownMillis: Long,
) {
    private val jolts = ArrayDeque<Long>()
    private var lastShake: Long? = null

    /** Whether this reading completes a shake. */
    fun onReading(
        x: Double,
        y: Double,
        z: Double,
        millis: Long,
    ): Boolean {
        val quietSince = lastShake
        if (quietSince != null && millis - quietSince < cooldownMillis) return false
        if (sqrt(x * x + y * y + z * z) < thresholdG) return false
        while (jolts.isNotEmpty() && millis - jolts.first() > windowMillis) jolts.removeFirst()
        if (jolts.isEmpty() || millis - jolts.last() >= MIN_JOLT_GAP_MILLIS) jolts.addLast(millis)
        if (jolts.size < peaks) return false
        jolts.clear()
        lastShake = millis
        return true
    }
}

internal fun shakeDetector(): ShakeDetector = ShakeDetector(SHAKE_THRESHOLD_G, SHAKE_PEAKS, SHAKE_WINDOW_MILLIS, SHAKE_COOLDOWN_MILLIS)

/** Calls [onShake] when the phone is shaken while [enabled]; listens to the motion sensor only then. */
@Composable
internal expect fun ShakeListener(
    enabled: Boolean,
    onShake: () -> Unit,
)

private const val SHAKE_THRESHOLD_G = 2.5
private const val SHAKE_PEAKS = 3
private const val SHAKE_WINDOW_MILLIS = 800L
private const val SHAKE_COOLDOWN_MILLIS = 1_500L
private const val MIN_JOLT_GAP_MILLIS = 80L
