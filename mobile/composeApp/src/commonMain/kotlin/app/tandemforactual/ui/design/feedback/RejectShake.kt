@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.design.feedback

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.design.theme.TandemMotion
import app.tandemforactual.ui.design.theme.tandemReduceMotion
import kotlin.math.PI
import kotlin.math.sin
import kotlinx.coroutines.launch

/** A short side-to-side shake that settles back to rest; [progress] rests at `1f`. */
@Stable
internal class RejectShake {
    val progress = Animatable(1f)

    /** How far from rest the shake is now, as a share of its widest swing. */
    val offsetFraction: Float
        get() {
            val p = progress.value
            return sin(p * SHAKE_SWINGS * 2 * PI).toFloat() * (1f - p)
        }
}

/**
 * Shakes this element and plays the reject haptic each time [rejected] turns true, but not when it's already true on
 * first show. While motion is reduced only the haptic plays.
 */
@Composable
internal fun Modifier.shakeOnReject(
    rejected: Boolean,
    shake: RejectShake = remember { RejectShake() },
): Modifier {
    val haptics = rememberTandemHaptics()
    val reduceMotion = tandemReduceMotion
    val scope = rememberCoroutineScope()
    val distance = with(LocalDensity.current) { SHAKE_DISTANCE.toPx() }
    val last = remember { booleanArrayOf(rejected) }
    SideEffect {
        if (rejected && !last[0]) {
            haptics.performEvenWhenReduced(HapticEvent.REJECT)
            if (!reduceMotion) {
                scope.launch {
                    shake.progress.snapTo(0f)
                    shake.progress.animateTo(1f, tween(TandemMotion.REJECT_SHAKE_MILLIS, easing = LinearEasing))
                }
            }
        }
        last[0] = rejected
    }
    return graphicsLayer { translationX = distance * shake.offsetFraction }
}

private const val SHAKE_SWINGS = 3
private val SHAKE_DISTANCE = 8.dp
