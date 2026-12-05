@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.design.charts

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.design.theme.TandemMotion
import app.tandemforactual.ui.design.theme.tandemMotionSpec
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.design.theme.tandemReduceMotion
import kotlin.math.abs

/**
 * One small bar per value, growing from zero when it appears. Bars share [range] so rows of them compare at a glance;
 * negatives hang below the zero line in the negative colour. While [selected] is set the other bars fade back.
 * Touching or dragging reports the bar under the finger through [onScrub], and lifting reports null.
 */
@Composable
internal fun SparkBars(
    values: List<Long>,
    range: Pair<Long, Long>,
    description: String,
    modifier: Modifier = Modifier,
    height: Dp = 36.dp,
    selected: Int? = null,
    onScrub: (Int?) -> Unit = {},
) {
    val palette = tandemPalette
    val reduceMotion = tandemReduceMotion
    val reveal = remember(values) { Animatable(0f) }
    LaunchedEffect(values) { reveal.animateTo(1f, tandemMotionSpec(reduceMotion, TandemMotion.CHART_REVEAL_MILLIS)) }
    val focus by animateFloatAsState(if (selected == null) 0f else 1f, tandemMotionSpec(reduceMotion, TandemMotion.REVEAL_MILLIS))
    val scrub = rememberUpdatedState(onScrub)
    val width = remember { FloatArray(1) }
    Canvas(
        modifier
            .fillMaxWidth()
            .height(height)
            .semantics { contentDescription = description }
            .chartScrubbing(
                values.size,
                onScrub = { at -> scrub.value(sparkBarIndexAt(at.x, width[0], values.size)) },
                onEnd = { scrub.value(null) },
            ),
    ) {
        width[0] = size.width
        if (values.isEmpty()) return@Canvas
        val (low, high) = range
        val span = (high - low).coerceAtLeast(1L).toFloat()
        val zeroY = if (low == 0L) size.height else size.height * high / span
        val slot = size.width / values.size
        val barWidth = (slot * 0.62f).coerceAtMost(18.dp.toPx())
        val radius = CornerRadius((barWidth / 2f).coerceAtMost(3.dp.toPx()))
        val minimum = 1.5.dp.toPx()
        values.forEachIndexed { index, value ->
            val alpha = if (index == selected) 1f else 1f - 0.6f * focus
            val color = (if (value < 0) palette.negative else palette.accent).copy(alpha = alpha)
            val x = slot * index + (slot - barWidth) / 2f
            if (value == 0L) {
                drawRoundRect(palette.border, Offset(x, (zeroY - minimum).coerceAtLeast(0f)), Size(barWidth, minimum), radius)
            } else {
                val length = (size.height * abs(value) / span * reveal.value).coerceAtLeast(minimum)
                val top = if (value > 0) zeroY - length else zeroY
                drawRoundRect(color, Offset(x, top), Size(barWidth, length), radius)
            }
        }
    }
}

/** The lowest and highest value, always taking in zero, for a set of [SparkBars] drawn to one scale. */
internal fun sparkBarRange(values: List<Long>): Pair<Long, Long> =
    (values.minOrNull() ?: 0L).coerceAtMost(0L) to (values.maxOrNull() ?: 0L).coerceAtLeast(0L)

internal fun sparkBarIndexAt(
    x: Float,
    width: Float,
    count: Int,
): Int? = if (count == 0 || width <= 0f) null else (x / width * count).toInt().coerceIn(0, count - 1)
