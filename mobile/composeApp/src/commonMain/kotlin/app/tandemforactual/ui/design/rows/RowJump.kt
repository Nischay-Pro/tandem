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
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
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
    val at: TimeSource.Monotonic.ValueTimeMark,
)

/** Takes the user to one row by its title: the first row shown with it scrolls into view once it sits still, takes focus and glows. */
@Stable
internal class RowJump {
    var pending: RowJumpRequest? by mutableStateOf(null)
        private set

    private var claimed: RowJumpRequest? = null

    fun jumpTo(
        title: String,
        opens: Boolean = false,
        at: TimeSource.Monotonic.ValueTimeMark = TimeSource.Monotonic.markNow(),
    ) {
        pending = RowJumpRequest(title, opens, at)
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

/**
 * Lets a search result take the user to this row, titled [title]; [open] is what the row does when tapped. The row keeps
 * the focus it was given until the user moves it.
 */
@Composable
internal fun Modifier.rowJumpTarget(
    title: String,
    open: (() -> Unit)? = null,
): Modifier {
    val jump = LocalRowJump.current ?: return this
    val request = jump.pending?.takeIf { it.title == title }
    var holdsFocus by remember { mutableStateOf(false) }
    return if (request != null || holdsFocus) then(rowJumpGlow(jump, request, open) { holdsFocus = it }) else this
}

private class RowPlacement {
    var coordinates: LayoutCoordinates? = null
}

@Composable
private fun rowJumpGlow(
    jump: RowJump,
    request: RowJumpRequest?,
    open: (() -> Unit)?,
    onFocus: (Boolean) -> Unit,
): Modifier {
    val relocation = remember { BringIntoViewRequester() }
    val focus = remember { FocusRequester() }
    val glow = remember { Animatable(0f) }
    val placement = remember { RowPlacement() }
    val margin = with(LocalDensity.current) { JUMP_MARGIN.toPx() }
    val reduceMotion = tandemReduceMotion
    val color = tandemPalette.accentSurface
    LaunchedEffect(request) {
        if (request == null || !jump.claim(request)) return@LaunchedEffect
        try {
            val row = awaitSettled(placement) ?: return@LaunchedEffect
            relocation.bringIntoView(Rect(0f, -margin, row.size.width.toFloat(), row.size.height + margin))
            if (request.opens && open != null) {
                open()
            } else {
                focus.requestFocus(FocusDirection.Enter)
                glowOnce(glow, reduceMotion)
            }
        } finally {
            jump.finish(request)
        }
    }
    return Modifier
        .bringIntoViewRequester(relocation)
        .onPlaced { placement.coordinates = it }
        .drawBehind { drawRect(color, alpha = glow.value) }
        .onFocusChanged { onFocus(it.hasFocus) }
        .focusRequester(focus)
        .focusable()
}

/** The row once it has stopped moving inside the window’s width, such as at the end of a page’s slide in; null if it never does in time. */
private suspend fun awaitSettled(placement: RowPlacement): LayoutCoordinates? {
    val start = withFrameMillis { it }
    var last: Offset? = null
    var stillFrames = 0
    while (withFrameMillis { it } - start < JUMP_WINDOW_MILLIS) {
        val row = placement.coordinates?.takeIf { it.isAttached && it.centerInWidth() }
        val position = row?.positionInRoot()
        stillFrames = if (position != null && position == last) stillFrames + 1 else 0
        last = position
        if (stillFrames >= SETTLED_FRAMES) return row
    }
    return null
}

private fun LayoutCoordinates.centerInWidth(): Boolean =
    (positionInRoot().x + size.width / 2f) in 0f..findRootCoordinates().size.width.toFloat()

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
private const val SETTLED_FRAMES = 2
private const val GLOW_HOLD_MILLIS = 900L
private const val GLOW_FADE_MILLIS = 600
