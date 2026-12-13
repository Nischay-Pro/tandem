package app.tandemforactual.ui.design.theme

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.ui.Alignment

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
