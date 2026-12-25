@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.core.ui
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.design.theme.TandemMotion
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.isNarrowWindow
import app.tandemforactual.ui.design.theme.rememberBreathingEmphasis
import app.tandemforactual.ui.design.theme.tandemMotionSpec
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.design.theme.tandemReduceMotion

@Composable
internal fun SyncStatusRing(
    icon: ImageVector,
    color: Color,
    active: Boolean,
    caption: String?,
) {
    val palette = tandemPalette
    val ringColor by animateColorAsState(color, tandemMotionSpec(tandemReduceMotion, TandemMotion.COLOR_MILLIS), label = "sync-ring")
    val emphasis = rememberBreathingEmphasis(active = active, durationMillis = 900, label = "sync-ring-breath")
    Column(
        Modifier.fillMaxWidth().padding(vertical = TandemSpacing.medium),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(TandemSpacing.medium),
    ) {
        Box(
            Modifier
                .size(if (isNarrowWindow()) RING_NARROW_SIZE else RING_SIZE)
                .graphicsLayer {
                    scaleX = RING_RESTING_SCALE + RING_BREATH_SCALE * emphasis
                    scaleY = RING_RESTING_SCALE + RING_BREATH_SCALE * emphasis
                }.clip(CircleShape)
                .background(ringColor.copy(alpha = 0.08f + 0.06f * (1f - emphasis)))
                .border(2.dp, ringColor.copy(alpha = 0.35f + 0.4f * (1f - emphasis)), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                icon,
                contentDescription = null,
                modifier = Modifier.size(if (isNarrowWindow()) RING_NARROW_ICON else RING_ICON),
                tint = ringColor,
            )
        }
        caption?.let { Text(it, color = palette.muted, fontSize = TandemTypography.compactBody) }
    }
}

private val RING_SIZE = 104.dp
private val RING_ICON = 40.dp
private val RING_NARROW_SIZE = 64.dp
private val RING_NARROW_ICON = 28.dp
private const val RING_RESTING_SCALE = 0.94f
private const val RING_BREATH_SCALE = 0.06f
