@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.design.feedback

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.design.theme.TandemMotion
import app.tandemforactual.ui.design.theme.tandemMotionSpec
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.design.theme.tandemReduceMotion
import kotlin.math.roundToInt

private const val MIN_MARKER_FRACTION = 0.01f

/**
 * A thin rounded bar filled to [fraction], from [start] when the fill is a span rather than a total, animating when the
 * value changes; screen readers hear how full it is.
 */
@Composable
internal fun ProgressBar(
    fraction: Float,
    color: Color,
    modifier: Modifier = Modifier,
    marker: Float? = null,
    style: ProgressBarStyle = ProgressBarStyle(tandemPalette.raised),
    start: Float = 0f,
) {
    val palette = tandemPalette
    val filled = fraction.coerceIn(0f, 1f)
    val shown by animateFloatAsState(
        filled,
        tandemMotionSpec(tandemReduceMotion, TandemMotion.REVEAL_MILLIS),
        label = "insight-progress",
    )
    val fill by animateColorAsState(
        color,
        tandemMotionSpec(tandemReduceMotion, TandemMotion.REVEAL_MILLIS),
        label = "insight-progress-colour",
    )
    Box(
        modifier
            .semantics { progressBarRangeInfo = ProgressBarRangeInfo(filled, 0f..1f) }
            .fillMaxWidth()
            .height(style.thickness)
            .clip(CircleShape)
            .background(style.track),
    ) {
        Box(
            Modifier
                .fillMaxHeight()
                .then(if (start > 0f) Modifier.fillSpan(start.coerceAtMost(1f), shown) else Modifier.fillMaxWidth(shown))
                .clip(CircleShape)
                .background(fill),
        )
        marker?.let { point ->
            Box(
                Modifier
                    .fillMaxWidth(point.coerceIn(MIN_MARKER_FRACTION, 1f))
                    .fillMaxHeight(),
                contentAlignment = Alignment.CenterEnd,
            ) {
                Box(Modifier.size(width = 2.dp, height = style.thickness).background(palette.text))
            }
        }
    }
}

private fun Modifier.fillSpan(
    from: Float,
    to: Float,
): Modifier =
    layout { measurable, constraints ->
        // A row may ask with no limit on the width, where there is no share of it to take.
        val room = if (constraints.hasBoundedWidth) constraints.maxWidth else constraints.minWidth
        val left = (room * from).roundToInt()
        val width = ((room * to).roundToInt() - left).coerceAtLeast(0)
        val placeable = measurable.measure(Constraints.fixed(width, constraints.maxHeight))
        layout(room, constraints.maxHeight) { placeable.placeRelative(left, 0) }
    }
