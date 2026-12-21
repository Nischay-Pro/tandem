@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.design.rows

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.tween
import androidx.compose.foundation.focusable
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.design.theme.TandemMotion
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.design.theme.tandemReduceMotion
import kotlin.time.TimeSource
import kotlinx.coroutines.delay

/** The row titled [title] that a search result is taking the user to; [opens] runs the row’s own action instead of showing it. */
internal class RowJumpRequest(
    val title: String,
    val opens: Boolean,
    val settleMillis: Long,
    val at: TimeSource.Monotonic.ValueTimeMark,
)

/** Takes the user to one row by its title: the first row shown with it scrolls into view, takes focus and glows for a moment. */
@Stable
internal class RowJump {
    var pending: RowJumpRequest? by mutableStateOf(null)
        private set

    private var claimed: RowJumpRequest? = null

    fun jumpTo(
        title: String,
        opens: Boolean = false,
        settleMillis: Long = 0L,
        at: TimeSource.Monotonic.ValueTimeMark = TimeSource.Monotonic.markNow(),
    ) {
        pending = RowJumpRequest(title, opens, settleMillis, at)
    }

    /** True for the first row to claim [request] while it is fresh; a request no row showed in time is dropped. */
    fun claim(request: RowJumpRequest): Boolean {
        if (pending !== request || claimed === request) return false
        if (request.at.elapsedNow().inWholeMilliseconds >= JUMP_WINDOW_MILLIS) {
            pending = null
            return false
        }
        claimed = request
        return true
    }

    fun finish(request: RowJumpRequest) {
        if (pending === request) pending = null
    }
}

/** The shell’s [RowJump]; null where rows must not take a jump, such as the search results themselves. */
internal val LocalRowJump = staticCompositionLocalOf<RowJump?> { null }

/** Lets a search result take the user to this row, titled [title]; [open] is what the row does when tapped. */
@Composable
internal fun Modifier.rowJumpTarget(
    title: String,
    open: (() -> Unit)? = null,
): Modifier {
    val jump = LocalRowJump.current
    val request = jump?.pending?.takeIf { it.title == title }
    return if (jump != null && request != null) then(rowJumpGlow(jump, request, open)) else this
}

@Composable
private fun rowJumpGlow(
    jump: RowJump,
    request: RowJumpRequest,
    open: (() -> Unit)?,
): Modifier {
    val relocation = remember { BringIntoViewRequester() }
    val focus = remember { FocusRequester() }
    val glow = remember { Animatable(0f) }
    var size by remember { mutableStateOf(IntSize.Zero) }
    val margin = with(LocalDensity.current) { JUMP_MARGIN.toPx() }
    val reduceMotion = tandemReduceMotion
    val color = tandemPalette.accentSurface
    LaunchedEffect(request) {
        if (!jump.claim(request)) return@LaunchedEffect
        try {
            if (request.settleMillis > 0) delay(request.settleMillis) else withFrameNanos {}
            relocation.bringIntoView(Rect(0f, -margin, size.width.toFloat(), size.height + margin))
            if (request.opens && open != null) {
                open()
            } else {
                focus.requestFocus()
                glowOnce(glow, reduceMotion)
            }
        } finally {
            jump.finish(request)
        }
    }
    return Modifier
        .bringIntoViewRequester(relocation)
        .onSizeChanged { size = it }
        .drawBehind { drawRect(color, alpha = glow.value) }
        .focusRequester(focus)
        .focusable()
}

private suspend fun glowOnce(
    glow: Animatable<Float, AnimationVector1D>,
    reduceMotion: Boolean,
) {
    if (reduceMotion) glow.snapTo(1f) else glow.animateTo(1f, tween(TandemMotion.REVEAL_MILLIS))
    delay(GLOW_HOLD_MILLIS)
    if (reduceMotion) glow.snapTo(0f) else glow.animateTo(0f, tween(GLOW_FADE_MILLIS))
}

private val JUMP_MARGIN = 96.dp
private const val JUMP_WINDOW_MILLIS = 3_000L
private const val GLOW_HOLD_MILLIS = 900L
private const val GLOW_FADE_MILLIS = 600
