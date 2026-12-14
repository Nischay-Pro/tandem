@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.design.feedback

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.core.FULL_TURN_DEGREES
import app.tandemforactual.ui.core.RING_START_DEGREES
import app.tandemforactual.ui.design.theme.TandemMotion
import app.tandemforactual.ui.design.theme.tandemMotionSpec
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.design.theme.tandemReduceMotion

private val RING_STROKE = 8.dp

/** How a [ProgressRing] draws: its unfilled [track], line [stroke], and how long the sweep takes. */
internal class ProgressRingStyle(
    val track: Color,
    val stroke: Dp = RING_STROKE,
    val sweepMillis: Int = TandemMotion.CHART_REVEAL_MILLIS,
)

/**
 * A round gauge filled clockwise from the top to [fraction], sweeping in when shown and easing to new values; reduce motion
 * snaps it. Screen readers hear [description] and how full it is, not the [content] drawn in the middle.
 */
@Composable
internal fun ProgressRing(
    fraction: Float,
    color: Color,
    description: String,
    diameter: Dp,
    style: ProgressRingStyle = ProgressRingStyle(tandemPalette.raised),
    content: @Composable BoxScope.() -> Unit = {},
) {
    val filled = fraction.coerceIn(0f, 1f)
    val reduceMotion = tandemReduceMotion
    val shown = remember { Animatable(if (reduceMotion) filled else 0f) }
    LaunchedEffect(filled, reduceMotion) { shown.animateTo(filled, tandemMotionSpec(reduceMotion, style.sweepMillis)) }
    val fill by animateColorAsState(color, tandemMotionSpec(reduceMotion, TandemMotion.REVEAL_MILLIS), label = "progress-ring-colour")
    val track = style.track
    Box(
        Modifier
            .size(diameter)
            .clearAndSetSemantics {
                contentDescription = description
                progressBarRangeInfo = ProgressBarRangeInfo(filled, 0f..1f)
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = style.stroke.toPx()
            val inset = stroke / 2
            val arcSize = Size(size.width - stroke, size.height - stroke)
            drawArc(track, RING_START_DEGREES, FULL_TURN_DEGREES, false, Offset(inset, inset), arcSize, style = Stroke(stroke))
            if (shown.value > 0f) {
                drawArc(
                    fill,
                    RING_START_DEGREES,
                    FULL_TURN_DEGREES * shown.value,
                    false,
                    Offset(inset, inset),
                    arcSize,
                    style = Stroke(stroke, cap = StrokeCap.Round),
                )
            }
        }
        content()
    }
}
