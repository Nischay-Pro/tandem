@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.design.inputs

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.Stroke
import app.tandemforactual.ui.design.theme.TandemLayout
import app.tandemforactual.ui.design.theme.TandemMotion
import app.tandemforactual.ui.design.theme.tandemMotionSpec
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.design.theme.tandemReduceMotion

private const val DOT_RESTING_SCALE = 0.5f

/** The radio drawing; the row or card around it owns the selection semantics. */
@Composable
internal fun TandemRadio(
    selected: Boolean,
    modifier: Modifier = Modifier,
) {
    val palette = tandemPalette
    val reduceMotion = tandemReduceMotion
    val ring by
        animateColorAsState(
            targetValue = if (selected) palette.accent else palette.outline,
            animationSpec = tandemMotionSpec(reduceMotion, TandemMotion.COLOR_MILLIS),
            label = "radio-ring",
        )
    val shown by
        animateFloatAsState(
            targetValue = if (selected) 1f else 0f,
            animationSpec = tandemMotionSpec(reduceMotion, TandemMotion.CONTROL_MILLIS),
            label = "radio-dot",
        )
    val dot = palette.accent
    Canvas(modifier.size(TandemLayout.radioSize)) {
        val ringWidth = TandemLayout.radioRingWidth.toPx()
        drawCircle(ring, radius = (size.minDimension - ringWidth) / 2, style = Stroke(ringWidth))
        if (shown > 0f) {
            val scale = DOT_RESTING_SCALE + (1f - DOT_RESTING_SCALE) * shown
            drawCircle(dot, radius = TandemLayout.radioDotSize.toPx() / 2 * scale, alpha = shown)
        }
    }
}
