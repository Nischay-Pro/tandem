@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.reports

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.design.theme.TandemMotion
import app.tandemforactual.ui.design.theme.TandemShapes
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.design.theme.tandemReduceMotion
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.reports_loading
import org.jetbrains.compose.resources.stringResource

private const val TITLE_LINE_WIDTH = 0.7f
private const val DETAIL_LINE_WIDTH = 0.4f

private val skeletonBarHeights = listOf(0.45f, 0.7f, 0.55f, 0.85f, 0.6f, 0.75f)

/** A pulsing summary line and bar chart in the report's shape, shown while its data loads. */
@Composable
internal fun ReportChartSkeleton(chartHeight: Dp) {
    val palette = tandemPalette
    val pulse =
        if (tandemReduceMotion) {
            remember { mutableFloatStateOf(0.6f) }
        } else {
            rememberInfiniteTransition(label = "report-skeleton")
                .animateFloat(
                    0.45f,
                    0.85f,
                    infiniteRepeatable(tween(TandemMotion.SKELETON_PULSE_MILLIS), RepeatMode.Reverse),
                    label = "report-skeleton-alpha",
                )
        }
    val shape = RoundedCornerShape(TandemShapes.small)
    val loading = stringResource(Res.string.reports_loading)
    Column(
        Modifier
            .fillMaxWidth()
            .graphicsLayer { alpha = pulse.value }
            .semantics { contentDescription = loading },
        verticalArrangement = Arrangement.spacedBy(TandemSpacing.medium),
    ) {
        Column(
            Modifier
                .fillMaxWidth(TITLE_LINE_WIDTH)
                .height(14.dp)
                .clip(shape)
                .background(palette.border),
        ) {}
        Column(
            Modifier
                .fillMaxWidth(DETAIL_LINE_WIDTH)
                .height(10.dp)
                .clip(shape)
                .background(palette.border),
        ) {}
        Canvas(Modifier.fillMaxWidth().height(chartHeight)) {
            val slot = size.width / skeletonBarHeights.size
            val barWidth = reportSpendingBarWidth(slot, density)
            val radius = CornerRadius(TandemShapes.small.toPx())
            skeletonBarHeights.forEachIndexed { index, fraction ->
                val barHeight = size.height * fraction
                drawRoundRect(
                    palette.border,
                    Offset(index * slot + (slot - barWidth) / 2f, size.height - barHeight),
                    Size(barWidth, barHeight),
                    radius,
                )
            }
        }
    }
}
