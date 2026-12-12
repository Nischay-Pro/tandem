package app.tandemforactual.ui.design.theme

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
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
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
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

internal fun tandemFadeEnter(
    reduceMotion: Boolean,
    durationMillis: Int = TandemMotion.REVEAL_MILLIS,
): EnterTransition = fadeIn(tandemMotionSpec(reduceMotion, durationMillis))

internal fun tandemFadeExit(
    reduceMotion: Boolean,
    durationMillis: Int = TandemMotion.REVEAL_MILLIS,
): ExitTransition = fadeOut(tandemMotionSpec(reduceMotion, durationMillis))

/** The incoming half of a fade through: the new content fades in while settling from slightly smaller. */
internal fun tandemFadeThroughEnter(reduceMotion: Boolean): EnterTransition =
    if (reduceMotion) {
        EnterTransition.None
    } else {
        fadeIn(tween(TandemMotion.FADE_THROUGH_MILLIS, easing = TandemMotion.enterEasing)) +
            scaleIn(tween(TandemMotion.FADE_THROUGH_MILLIS, easing = TandemMotion.emphasizedEasing), TandemMotion.FADE_THROUGH_SCALE)
    }

internal fun tandemRevealEnter(
    reduceMotion: Boolean,
    durationMillis: Int = TandemMotion.REVEAL_MILLIS,
): EnterTransition =
    expandVertically(animationSpec = tandemMotionSpec(reduceMotion, durationMillis)) +
        tandemFadeEnter(reduceMotion, durationMillis)

internal fun tandemRevealExit(
    reduceMotion: Boolean,
    durationMillis: Int = TandemMotion.REVEAL_MILLIS,
): ExitTransition =
    shrinkVertically(animationSpec = tandemMotionSpec(reduceMotion, durationMillis)) +
        tandemFadeExit(reduceMotion, durationMillis)

internal fun tandemSheetEnter(reduceMotion: Boolean): EnterTransition =
    slideInVertically(tandemMotionSpec(reduceMotion, TandemMotion.SHEET_MILLIS)) { it }

internal fun tandemSheetExit(reduceMotion: Boolean): ExitTransition =
    slideOutVertically(tandemMotionSpec(reduceMotion, TandemMotion.SHEET_MILLIS)) { it }

/** A floating editor settles in from slightly smaller, the way a dialog appears, instead of rising like a sheet. */
internal fun tandemDialogEnter(reduceMotion: Boolean): EnterTransition =
    if (reduceMotion) {
        fadeIn(tween(TandemMotion.CONTROL_MILLIS))
    } else {
        scaleIn(tween(TandemMotion.SHEET_MILLIS, easing = TandemMotion.emphasizedEasing), initialScale = 0.94f) +
            fadeIn(tween(TandemMotion.REVEAL_MILLIS, easing = TandemMotion.enterEasing))
    }

internal fun tandemDialogExit(reduceMotion: Boolean): ExitTransition =
    if (reduceMotion) {
        fadeOut(tween(TandemMotion.CONTROL_MILLIS))
    } else {
        scaleOut(tween(TandemMotion.REVEAL_MILLIS, easing = TandemMotion.exitEasing), targetScale = 0.96f) +
            fadeOut(tween(TandemMotion.REVEAL_MILLIS, easing = TandemMotion.exitEasing))
    }

/** A side pane grows in from the trailing edge, pushing the page beside it over instead of covering it. */
internal fun tandemPaneEnter(reduceMotion: Boolean): EnterTransition =
    expandHorizontally(tandemMotionSpec(reduceMotion, TandemMotion.ROUTE_MILLIS), Alignment.Start) +
        tandemFadeEnter(reduceMotion, TandemMotion.REVEAL_MILLIS)

internal fun tandemPaneExit(reduceMotion: Boolean): ExitTransition =
    shrinkHorizontally(tandemMotionSpec(reduceMotion, TandemMotion.ROUTE_MILLIS), Alignment.Start) +
        tandemFadeExit(reduceMotion, TandemMotion.CROSSFADE_MILLIS)

internal fun tandemBottomBarEnter(reduceMotion: Boolean): EnterTransition =
    slideInVertically(tandemMotionSpec(reduceMotion, TandemMotion.ROUTE_MILLIS)) { it } +
        tandemFadeEnter(reduceMotion, TandemMotion.CROSSFADE_MILLIS)

internal fun tandemBottomBarExit(reduceMotion: Boolean): ExitTransition =
    slideOutVertically(tandemMotionSpec(reduceMotion, TandemMotion.ROUTE_MILLIS)) { it } +
        tandemFadeExit(reduceMotion, TandemMotion.CROSSFADE_MILLIS)

/** Floating buttons glide off the bottom edge and back, instead of being clipped like an expanding section. */
internal fun tandemFloatingEnter(reduceMotion: Boolean): EnterTransition =
    if (reduceMotion) {
        fadeIn(tween(TandemMotion.CONTROL_MILLIS))
    } else {
        slideInVertically(spring(dampingRatio = 0.9f, stiffness = Spring.StiffnessMediumLow)) { it * 2 } +
            fadeIn(tween(TandemMotion.REVEAL_MILLIS, easing = TandemMotion.enterEasing))
    }

internal fun tandemFloatingExit(reduceMotion: Boolean): ExitTransition =
    if (reduceMotion) {
        fadeOut(tween(TandemMotion.CONTROL_MILLIS))
    } else {
        slideOutVertically(spring(dampingRatio = 1f, stiffness = Spring.StiffnessMediumLow)) { it * 2 } +
            fadeOut(tween(TandemMotion.REVEAL_MILLIS, easing = TandemMotion.exitEasing))
    }

/** A floating button's label slides in and out with the width change, so pill and circle morph in one motion. */
internal fun tandemLabelEnter(reduceMotion: Boolean): EnterTransition =
    if (reduceMotion) {
        fadeIn(tween(TandemMotion.CONTROL_MILLIS))
    } else {
        expandHorizontally(spring(dampingRatio = 0.9f, stiffness = Spring.StiffnessMediumLow), Alignment.Start) +
            fadeIn(tween(TandemMotion.REVEAL_MILLIS, easing = TandemMotion.enterEasing))
    }

internal fun tandemLabelExit(reduceMotion: Boolean): ExitTransition =
    if (reduceMotion) {
        fadeOut(tween(TandemMotion.CONTROL_MILLIS))
    } else {
        shrinkHorizontally(spring(dampingRatio = 1f, stiffness = Spring.StiffnessMediumLow), Alignment.Start) +
            fadeOut(tween(TandemMotion.CONTROL_MILLIS, easing = TandemMotion.exitEasing))
    }
