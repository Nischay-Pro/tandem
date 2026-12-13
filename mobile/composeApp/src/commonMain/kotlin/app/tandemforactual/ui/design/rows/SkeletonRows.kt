@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.design.rows

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.design.theme.TandemLayout
import app.tandemforactual.ui.design.theme.TandemMotion
import app.tandemforactual.ui.design.theme.TandemShapes
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.design.theme.tandemReduceMotion
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.skeleton_loading
import org.jetbrains.compose.resources.stringResource

private const val SKELETON_TITLE_LONG = 0.55f
private const val SKELETON_TITLE_SHORT = 0.4f
private const val SKELETON_DETAIL_SHORT = 0.35f
private const val SKELETON_DETAIL_LONG = 0.5f

/** Placeholder rows shaped like list rows, shown while the first page of a list loads. */
@Composable
internal fun SkeletonRows(
    count: Int = 6,
    modifier: Modifier = Modifier,
) {
    val palette = tandemPalette
    val pulse =
        if (tandemReduceMotion) {
            remember { mutableFloatStateOf(0.6f) }
        } else {
            rememberInfiniteTransition(label = "skeleton")
                .animateFloat(
                    0.45f,
                    0.85f,
                    infiniteRepeatable(tween(TandemMotion.SKELETON_PULSE_MILLIS), RepeatMode.Reverse),
                    label = "skeleton-alpha",
                )
        }
    val shape = RoundedCornerShape(TandemShapes.small)
    val loading = stringResource(Res.string.skeleton_loading)
    Column(modifier.fillMaxWidth().graphicsLayer { alpha = pulse.value }.semantics { contentDescription = loading }) {
        repeat(count) { index ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = TandemLayout.listRowMinHeight)
                    .padding(horizontal = TandemLayout.listRowHorizontalInset, vertical = TandemLayout.listRowVerticalInset),
                horizontalArrangement = Arrangement.spacedBy(TandemLayout.listRowGap),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    Modifier
                        .size(TandemLayout.listRowLeadingSize)
                        .clip(RoundedCornerShape(TandemShapes.medium))
                        .background(palette.border),
                ) {}
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(TandemSpacing.small)) {
                    Row(
                        Modifier
                            .fillMaxWidth(if (index % 2 == 0) SKELETON_TITLE_LONG else SKELETON_TITLE_SHORT)
                            .height(12.dp)
                            .clip(shape)
                            .background(palette.border),
                    ) {}
                    Row(
                        Modifier
                            .fillMaxWidth(if (index % 2 == 0) SKELETON_DETAIL_SHORT else SKELETON_DETAIL_LONG)
                            .height(10.dp)
                            .clip(shape)
                            .background(palette.border),
                    ) {}
                }
                Row(Modifier.size(width = 56.dp, height = 12.dp).clip(shape).background(palette.border)) {}
            }
        }
    }
}
