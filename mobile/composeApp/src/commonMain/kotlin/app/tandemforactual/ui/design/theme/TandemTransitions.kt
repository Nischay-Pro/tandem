package app.tandemforactual.ui.design.theme

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically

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
