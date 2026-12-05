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
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.design.theme.TandemMotion
import app.tandemforactual.ui.design.theme.tandemMotionSpec
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.design.theme.tandemReduceMotion

/** The track and thickness of a [ProgressBar]. */
internal class ProgressBarStyle(
    val track: Color,
    val thickness: Dp = 6.dp,
)

/** A thin rounded bar filled to [fraction], animating when the value changes; screen readers hear how full it is. */
@Composable
internal fun ProgressBar(
    fraction: Float,
    color: Color,
    modifier: Modifier = Modifier,
    marker: Float? = null,
    style: ProgressBarStyle = ProgressBarStyle(tandemPalette.raised),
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
                .fillMaxWidth(shown)
                .clip(CircleShape)
                .background(fill),
        )
        marker?.let { point ->
            Box(
                Modifier
                    .fillMaxWidth(point.coerceIn(0.01f, 1f))
                    .fillMaxHeight(),
                contentAlignment = Alignment.CenterEnd,
            ) {
                Box(Modifier.size(width = 2.dp, height = style.thickness).background(palette.text))
            }
        }
    }
}
