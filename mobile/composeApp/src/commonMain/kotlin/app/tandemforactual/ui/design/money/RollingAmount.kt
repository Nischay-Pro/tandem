@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.design.money

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.IntOffset
import app.tandemforactual.ui.design.theme.TandemMotion
import app.tandemforactual.ui.design.theme.tandemFadeEnter
import app.tandemforactual.ui.design.theme.tandemFadeExit
import app.tandemforactual.ui.design.theme.tandemMotionSpec
import app.tandemforactual.ui.design.theme.tandemReduceMotion

/**
 * Which way a changed amount rolls: `1` when it grew, `-1` when it shrank, `0` when the figure is the same or either
 * side isn't a number. Reads the digits and a leading minus or bracket, so it works on any formatted currency.
 */
internal fun amountRollDirection(
    from: String,
    to: String,
): Int {
    val before = signedDigits(from) ?: return 0
    val after = signedDigits(to) ?: return 0
    return after.compareTo(before)
}

private fun signedDigits(amount: String): Long? {
    val magnitude = amount.filter(Char::isDigit).toLongOrNull() ?: return null
    val negative = '-' in amount || '−' in amount || amount.trim().startsWith('(')
    return if (negative) -magnitude else magnitude
}

/** Rolls a changed amount like an odometer: up when it grew, down when it shrank. Still when motion is reduced. */
@Composable
internal fun RollingAmount(
    text: String,
    modifier: Modifier,
    alignment: Alignment,
    content: @Composable (String) -> Unit,
) {
    val reduceMotion = tandemReduceMotion
    AnimatedContent(
        targetState = text,
        modifier = modifier.clearAndSetSemantics { this.text = AnnotatedString(text) },
        contentAlignment = alignment,
        transitionSpec = {
            val direction = amountRollDirection(initialState, targetState)
            when {
                reduceMotion -> {
                    EnterTransition.None togetherWith ExitTransition.None
                }

                direction == 0 -> {
                    tandemFadeEnter(false, TandemMotion.CROSSFADE_MILLIS) togetherWith tandemFadeExit(false)
                }

                else -> {
                    val roll = spring(Spring.DampingRatioNoBouncy, Spring.StiffnessMediumLow, IntOffset.VisibilityThreshold)
                    val fade = tween<Float>(TandemMotion.REVEAL_MILLIS, easing = TandemMotion.movementEasing)
                    (slideInVertically(roll) { it * direction } + fadeIn(fade)) togetherWith
                        (slideOutVertically(roll) { -it * direction } + fadeOut(fade))
                }
            } using SizeTransform(clip = true) { _, _ -> tandemMotionSpec(reduceMotion, TandemMotion.CONTENT_SIZE_MILLIS) }
        },
        label = "tandem-rolling-amount",
    ) { shown -> content(shown) }
}
