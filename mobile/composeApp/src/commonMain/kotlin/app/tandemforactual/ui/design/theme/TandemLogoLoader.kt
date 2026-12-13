@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.design.theme

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import kotlin.math.hypot

private const val MARK_UNITS = 1_248f
private const val STROKE_UNITS = 100f
private const val EXCHANGE_MILLIS = 2_000
private val exchangeEasing = CubicBezierEasing(0.65f, 0f, 0.45f, 1f)
private val exchangeControl = Offset(230f, -90f)
private val exchangeEnd = Offset(180f, 104.57378f)
private val arcLengths = exchangeArcLengths(samples = 48)
private val upperBarStart = Offset(180f, 365f)
private val upperBarEnd = Offset(880f, 165f)
private val lowerBarStart = Offset(360f, 469.57378f)
private val lowerBarEnd = Offset(1_060f, 269.57378f)
private val stemTop = Offset(620f, 239.28572f)
private val stemBottom = Offset(620f, 1_112.8989f)
private const val LOADER_CORNER_PERCENT = 25
private const val HALF_EXCHANGE = 0.5f

/** The Tandem mark with its two bars trading places, for full-screen waits. Rests on the static mark when motion is reduced. */
@Composable
internal fun TandemLogoLoader(
    modifier: Modifier = Modifier,
    contentDescription: String = "Tandem",
) {
    val palette = tandemPalette
    val dark = palette.background.luminance() < 0.5f
    val background = if (dark) TandemBrandPurple else palette.surface
    val stroke = if (dark) palette.text else TandemBrandPurple
    val cycle =
        if (tandemReduceMotion) {
            0f
        } else {
            rememberInfiniteTransition(label = "tandem-logo-loader")
                .animateFloat(
                    initialValue = 0f,
                    targetValue = 1f,
                    animationSpec = infiniteRepeatable(tween(EXCHANGE_MILLIS, easing = LinearEasing)),
                    label = "tandem-logo-exchange",
                ).value
        }
    Canvas(
        modifier
            .clip(RoundedCornerShape(LOADER_CORNER_PERCENT))
            .semantics { this.contentDescription = contentDescription },
    ) {
        drawRect(background)
        drawMark(exchangeOffset(cycle), stroke)
    }
}

/** Where the upper bar sits, in mark units, [cycle] of the way through one exchange; the lower bar mirrors it. */
internal fun exchangeOffset(cycle: Float): Offset {
    val travelled =
        when {
            cycle < 0.10f -> 0f
            cycle < 0.44f -> HALF_EXCHANGE * exchangeEasing.transform((cycle - 0.10f) / 0.34f)
            cycle < 0.56f -> HALF_EXCHANGE
            cycle < 0.90f -> HALF_EXCHANGE + HALF_EXCHANGE * exchangeEasing.transform((cycle - 0.56f) / 0.34f)
            else -> 1f
        }
    return if (travelled <= HALF_EXCHANGE) {
        quadraticPoint(parameterAtArc(travelled * 2f))
    } else {
        exchangeEnd - quadraticPoint(parameterAtArc((travelled - HALF_EXCHANGE) * 2f))
    }
}

private fun DrawScope.drawMark(
    offset: Offset,
    color: Color,
) {
    val scale = size.minDimension / MARK_UNITS
    val width = STROKE_UNITS * scale

    fun bar(
        start: Offset,
        end: Offset,
    ) = drawLine(color, start * scale, end * scale, strokeWidth = width)

    bar(upperBarStart + offset, upperBarEnd + offset)
    bar(lowerBarStart - offset, lowerBarEnd - offset)
    bar(stemTop, stemBottom)
}

private fun quadraticPoint(t: Float): Offset {
    val inverse = 1f - t
    return exchangeControl * (2f * inverse * t) + exchangeEnd * (t * t)
}

private fun exchangeArcLengths(samples: Int): FloatArray {
    val lengths = FloatArray(samples + 1)
    var previous = Offset.Zero
    for (index in 1..samples) {
        val point = quadraticPoint(index.toFloat() / samples)
        lengths[index] = lengths[index - 1] + hypot(point.x - previous.x, point.y - previous.y)
        previous = point
    }
    return lengths
}

private fun parameterAtArc(fraction: Float): Float {
    val target = fraction.coerceIn(0f, 1f) * arcLengths.last()
    val upper = arcLengths.indexOfFirst { it >= target }.coerceAtLeast(1)
    val span = arcLengths[upper] - arcLengths[upper - 1]
    val within = if (span > 0f) (target - arcLengths[upper - 1]) / span else 0f
    return (upper - 1 + within) / (arcLengths.size - 1)
}
