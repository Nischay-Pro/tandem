@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.design.rows

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.tween
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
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
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.design.theme.TandemMotion
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.design.theme.tandemReduceMotion
import kotlinx.coroutines.delay

/**
 * The row titled [title] that a search result is taking the user to; [opens] runs the row’s own action instead of
 * showing it. When that row isn’t shown, such as while the switch that reveals it is off, the row titled [fallback] is.
 */
internal class RowJumpRequest(
    val title: String,
    val opens: Boolean,
    val fallback: String?,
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
        fallback: String? = null,
    ) {
        pending = RowJumpRequest(title, opens, fallback)
    }

    /** True for the first row to claim [request] while it is still waiting. */
    fun claim(request: RowJumpRequest): Boolean {
        if (pending !== request || claimed === request) return false
        claimed = request
        return true
    }

    /** Drops [request] if no row has claimed it, so a row shown much later doesn’t jump. */
    fun expire(request: RowJumpRequest) {
        if (pending === request && claimed !== request) pending = null
    }

    fun finish(request: RowJumpRequest) {
        if (pending === request) pending = null
    }
}

/** The shell’s [RowJump]; null where rows must not take a jump, such as the search results themselves. */
internal val LocalRowJump = staticCompositionLocalOf<RowJump?> { null }

/** Gives [content] the rows [jump] can take the user to, and drops a request no row claims within the window’s frames. */
@Composable
internal fun ProvideRowJump(
    jump: RowJump,
    content: @Composable () -> Unit,
) {
    val request = jump.pending
    LaunchedEffect(request) {
        if (request != null) {
            awaitFrameWindow()
            jump.expire(request)
        }
    }
    CompositionLocalProvider(LocalRowJump provides jump, content = content)
}

private suspend fun awaitFrameWindow() {
    val start = withFrameMillis { it }
    do {
        val now = withFrameMillis { it }
    } while (now - start < JUMP_WINDOW_MILLIS)
}

/** A page’s own scrolling and where it shows, which a jump moves at once instead of animating while motion is reduced. */
internal class RowJumpScroll(
    val scroll: ScrollableState,
) {
    val viewport = RowPlacement()
}

internal val LocalRowJumpScroll = staticCompositionLocalOf<RowJumpScroll?> { null }

/**
 * Lets jumps to rows in [content] snap [scroll] while motion is reduced. [content] puts the modifier it is given on the
 * node that [scroll] scrolls inside, so no layout node is added.
 */
@Composable
internal fun ProvideRowJumpScroll(
    scroll: ScrollableState,
    content: @Composable (viewport: Modifier) -> Unit,
) {
    val jumpScroll = remember(scroll) { RowJumpScroll(scroll) }
    CompositionLocalProvider(LocalRowJumpScroll provides jumpScroll) {
        content(Modifier.onPlaced { jumpScroll.viewport.coordinates = it })
    }
}

/**
 * Lets a search result take the user to this row, titled [title]; [activate] is what the row does when tapped, and what
 * Enter or Space does while the jump’s focus is on it. The row keeps that focus until the user moves it.
 */
@Composable
internal fun Modifier.rowJumpTarget(
    title: String,
    activate: (() -> Unit)? = null,
): Modifier {
    val jump = LocalRowJump.current ?: return this
    val request = jump.pending?.takeIf { it.title == title || it.fallback == title }
    var holdsFocus by remember { mutableStateOf(false) }
    return if (request != null || holdsFocus) {
        then(rowJumpGlow(RowJumpTarget(jump, request, title, activate)) { holdsFocus = it })
    } else {
        this
    }
}

private class RowJumpTarget(
    val jump: RowJump,
    val request: RowJumpRequest?,
    val title: String,
    val activate: (() -> Unit)?,
)

internal class RowPlacement {
    var coordinates: LayoutCoordinates? = null
    var focused = false
}

@Composable
private fun rowJumpGlow(
    target: RowJumpTarget,
    onFocus: (Boolean) -> Unit,
): Modifier {
    val relocation = remember { BringIntoViewRequester() }
    val focus = remember { FocusRequester() }
    val glow = remember { Animatable(0f) }
    val placement = remember { RowPlacement() }
    val margin = with(LocalDensity.current) { JUMP_MARGIN.toPx() }
    val reduceMotion = tandemReduceMotion
    val snapScroll = LocalRowJumpScroll.current?.takeIf { reduceMotion }
    val color = tandemPalette.accentSurface
    LaunchedEffect(target.request) {
        val request = target.request ?: return@LaunchedEffect
        val primary = request.title == target.title
        if (primary && !target.jump.claim(request)) return@LaunchedEffect
        val row = awaitSettled(placement)
        if (!primary && (row == null || !target.jump.claim(request))) return@LaunchedEffect
        try {
            if (row == null) return@LaunchedEffect
            scrollIntoView(snapScroll, relocation, row, margin)
            val open = target.activate
            if (primary && request.opens && open != null) {
                open()
            } else {
                focus.requestFocus(FocusDirection.Enter)
                glowOnce(glow, reduceMotion)
            }
        } finally {
            target.jump.finish(request)
        }
    }
    return Modifier
        .bringIntoViewRequester(relocation)
        .onPlaced { placement.coordinates = it }
        .drawBehind { drawRect(color, alpha = glow.value) }
        .onFocusChanged {
            placement.focused = it.isFocused
            onFocus(it.hasFocus)
        }.onKeyEvent { event -> placement.focused && activatesRow(event, target.activate) }
        .focusRequester(focus)
        .focusable()
}

/** Runs [activate] for Enter, Space or a D-pad center press let go, as the row’s own click or switch would. */
private fun activatesRow(
    event: KeyEvent,
    activate: (() -> Unit)?,
): Boolean {
    if (activate == null || event.type != KeyEventType.KeyUp || event.key !in ACTIVATE_KEYS) return false
    activate()
    return true
}

private fun LayoutCoordinates.withMargin(margin: Float): Rect = Rect(0f, -margin, size.width.toFloat(), size.height + margin)

/**
 * Brings [row] into view with [margin] above and below. With [jumpScroll], while motion is reduced, the page moves at
 * once just far enough; without it, or before its page has placed where it shows, the page scrolls there.
 */
private suspend fun scrollIntoView(
    jumpScroll: RowJumpScroll?,
    relocation: BringIntoViewRequester,
    row: LayoutCoordinates,
    margin: Float,
) {
    val viewport = jumpScroll?.viewport?.coordinates?.takeIf { it.isAttached }
    if (jumpScroll == null || viewport == null) {
        relocation.bringIntoView(row.withMargin(margin))
        return
    }
    val bounds = viewport.localBoundingBoxOf(row, clipBounds = false)
    val height = viewport.size.height.toFloat()
    val room = margin.coerceAtMost(((height - bounds.height) / 2).coerceAtLeast(0f))
    val distance =
        when {
            bounds.top < room -> bounds.top - room
            bounds.bottom > height - room -> bounds.bottom - (height - room)
            else -> 0f
        }
    if (distance != 0f) jumpScroll.scroll.scrollBy(distance)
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
private val ACTIVATE_KEYS = setOf(Key.Enter, Key.NumPadEnter, Key.Spacebar, Key.DirectionCenter)
private const val JUMP_WINDOW_MILLIS = 3_000L
private const val SETTLED_FRAMES = 2
private const val GLOW_HOLD_MILLIS = 900L
private const val GLOW_FADE_MILLIS = 600
