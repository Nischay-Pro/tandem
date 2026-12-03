package app.tandemforactual.ui.design.inputs

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import app.tandemforactual.ui.design.theme.TandemMotion
import app.tandemforactual.ui.design.theme.tandemReduceMotion

/** The scale a pressable settles to while [pressed], springing back on release; stays at `1f` while motion is reduced. */
internal fun pressedScale(
    pressed: Boolean,
    reduceMotion: Boolean,
): Float = if (pressed && !reduceMotion) TandemMotion.PRESSED_SCALE else 1f

/**
 * Sinks the element slightly while [interactionSource] is pressed. Pass the same source to the element's `clickable` so
 * the press scale and its ripple come from one touch.
 */
@Composable
internal fun Modifier.tandemPressable(interactionSource: InteractionSource): Modifier {
    val pressed by interactionSource.collectIsPressedAsState()
    val scale =
        animateFloatAsState(
            targetValue = pressedScale(pressed, tandemReduceMotion),
            animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
            label = "tandem-press-scale",
        )
    return graphicsLayer {
        scaleX = scale.value
        scaleY = scale.value
    }
}
