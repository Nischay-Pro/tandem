package app.tandemforactual.ui.design.theme

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import kotlinx.coroutines.delay

/** Shared timing for app transitions so navigation and state changes feel like one system. */
internal object TandemMotion {
    const val ROUTE_MILLIS = 340
    const val CHART_REVEAL_MILLIS = 900
    const val SHEET_MILLIS = 360
    const val COLOR_MILLIS = 200
    const val CONTROL_MILLIS = 180
    const val CONTENT_SIZE_MILLIS = 200
    const val REVEAL_MILLIS = 200
    const val STATUS_CHANGE_MILLIS = 160
    const val CROSSFADE_MILLIS = 100
    const val TAB_TRANSITION_MILLIS = 210
    const val TAB_EXIT_MILLIS = 90
    const val ROUTE_PARALLAX = 0.25f
    const val ROUTE_COVERED_ALPHA = 0.55f
    const val BACK_CANCEL_MILLIS = 200
    const val BREATH_MILLIS = 1_600
    const val CALM_BREATH_MILLIS = 2_000
    const val RESTING_BREATHS = 3
    const val SKELETON_PULSE_MILLIS = 900
    const val FADE_THROUGH_MILLIS = 210
    const val FADE_THROUGH_SCALE = 0.92f
    const val PRESSED_SCALE = 0.97f
    const val BACK_PREVIEW_SCALE = 0.9f
    const val BACK_PREVIEW_ALPHA = 0.85f
    const val REJECT_SHAKE_MILLIS = 360

    val enterEasing = LinearOutSlowInEasing
    val exitEasing = FastOutLinearInEasing
    val movementEasing = FastOutSlowInEasing
    val emphasizedEasing = CubicBezierEasing(0.2f, 0f, 0f, 1f)
}

/**
 * Returns a breathing emphasis in `0f..1f` while [active] and motion isn't reduced, settling back to `1f` when idle.
 * Only creates an infinite transition when active so resting UI stops ticking.
 */
@Composable
internal fun rememberBreathingEmphasis(
    active: Boolean,
    durationMillis: Int = TandemMotion.BREATH_MILLIS,
    label: String = "tandem-breath",
): Float {
    val reduceMotion = tandemReduceMotion
    val phase =
        if (active && !reduceMotion) {
            rememberInfiniteTransition(label = label)
                .animateFloat(
                    initialValue = 1f,
                    targetValue = 0f,
                    animationSpec = infiniteRepeatable(tween(durationMillis, easing = TandemMotion.movementEasing), RepeatMode.Reverse),
                    label = "$label-phase",
                ).value
        } else {
            1f
        }
    return animateFloatAsState(
        targetValue = phase,
        animationSpec = if (reduceMotion) snap() else spring(stiffness = Spring.StiffnessMediumLow),
        label = "$label-emphasis",
    ).value
}

/** True while [active], but for only [breaths] full breaths when given, so resting UI stops redrawing. */
@Composable
internal fun rememberBreathingFor(
    active: Boolean,
    breaths: Int?,
    durationMillis: Int,
): Boolean {
    var breathing by remember { mutableStateOf(active) }
    LaunchedEffect(active, breaths, durationMillis) {
        breathing = active
        if (active && breaths != null) {
            delay(2L * breaths * durationMillis)
            breathing = false
        }
    }
    return breathing
}

/**
 * Applies a gentle scale and alpha breath driven by [rememberBreathingEmphasis], resting at `1f` when inactive or
 * reduced, or after [breaths] breaths; null breathes for as long as [active].
 */
@Composable
internal fun Modifier.tandemBreathing(
    active: Boolean = true,
    minScale: Float = 0.94f,
    minAlpha: Float = 0.72f,
    durationMillis: Int = TandemMotion.BREATH_MILLIS,
    label: String = "tandem-breath",
    breaths: Int? = TandemMotion.RESTING_BREATHS,
): Modifier {
    val breathing = rememberBreathingFor(active, breaths, durationMillis)
    val emphasis = rememberBreathingEmphasis(active = breathing, durationMillis = durationMillis, label = label)
    return graphicsLayer {
        val scale = minScale + (1f - minScale) * emphasis
        scaleX = scale
        scaleY = scale
        alpha = minAlpha + (1f - minAlpha) * emphasis
    }
}

internal fun <T> tandemMotionSpec(
    reduceMotion: Boolean,
    durationMillis: Int,
): FiniteAnimationSpec<T> =
    if (reduceMotion) {
        snap()
    } else {
        tween(durationMillis, easing = TandemMotion.movementEasing)
    }
