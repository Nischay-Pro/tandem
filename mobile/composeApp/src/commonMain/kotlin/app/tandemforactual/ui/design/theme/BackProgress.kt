package app.tandemforactual.ui.design.theme

import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

private const val BACK_PREVIEW_SHIFT_WIDTH_DIVISOR = 20f

/**
 * How far a predictive back gesture has pulled an overlay, for [backProgress] to preview. Feed it from
 * [TandemBackHandler]'s `onBackProgress`; a cancelled gesture springs back to rest.
 */
@Stable
internal class BackProgress internal constructor(
    private val scope: CoroutineScope,
) {
    var progress by mutableFloatStateOf(0f)
        private set
    var direction by mutableFloatStateOf(1f)
        private set
    internal var committed by mutableStateOf(false)
        private set
    internal var reduceMotion = false
    internal var wasActive = false
    private var release: Job? = null

    fun update(
        progress: Float,
        direction: Float,
    ) {
        when {
            progress >= 1f -> {
                release?.cancel()
                this.progress = 1f
                committed = true
            }

            progress > 0f -> {
                release?.cancel()
                this.direction = direction
                this.progress = progress
            }

            else -> {
                settle()
            }
        }
    }

    /** Springs the preview back to rest, as when the gesture is cancelled or the overlay stays open after back. */
    internal fun settle() {
        committed = false
        if (progress == 0f) return
        release?.cancel()
        val spec: AnimationSpec<Float> = if (reduceMotion) snap() else spring(stiffness = Spring.StiffnessMediumLow)
        release = scope.launch { animate(progress, 0f, animationSpec = spec) { value, _ -> progress = value } }
    }

    internal fun reset() {
        release?.cancel()
        committed = false
        progress = 0f
    }
}

/**
 * Remembers a [BackProgress] for an overlay that shows while [active]. It returns to rest each time the overlay opens
 * again, and springs back if back was handled but the overlay is still open (a discard prompt, say).
 */
@Composable
internal fun rememberBackProgress(active: Boolean): BackProgress {
    val scope = rememberCoroutineScope()
    val back = remember { BackProgress(scope).apply { wasActive = active } }
    val reduceMotion = tandemReduceMotion
    val committed = back.committed
    SideEffect {
        back.reduceMotion = reduceMotion
        when {
            active && !back.wasActive -> back.reset()
            active && committed -> back.settle()
        }
        back.wasActive = active
    }
    return back
}

/** Previews [back]: the content shrinks toward the centre, shifts with the swipe, dims a little and rounds its corners. */
internal fun Modifier.backProgress(back: BackProgress): Modifier =
    graphicsLayer {
        val progress = back.progress
        if (progress > 0f) {
            val scale = 1f - (1f - TandemMotion.BACK_PREVIEW_SCALE) * progress
            scaleX = scale
            scaleY = scale
            translationX = back.direction * progress * (size.width / BACK_PREVIEW_SHIFT_WIDTH_DIVISOR - 8.dp.toPx()).coerceAtLeast(0f)
            alpha = 1f - (1f - TandemMotion.BACK_PREVIEW_ALPHA) * progress
            shape = RoundedCornerShape(TandemShapes.large * progress)
            clip = true
        }
    }
