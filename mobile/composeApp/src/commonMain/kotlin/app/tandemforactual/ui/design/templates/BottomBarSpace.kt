package app.tandemforactual.ui.design.templates

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset
import kotlin.math.roundToInt

/**
 * The strip a floating bottom bar covers at the foot of a page. The page is kept clear of it, unless a scrolling list
 * reaches the page's foot: then the list runs on under the bar and pads its own end, so nothing else ends up beneath it.
 */
@Stable
internal class BottomBarSpace(
    private val clearancePx: State<Float>,
) {
    private val listBottomsPx = mutableMapOf<Any, Float>()
    private var pageBottomPx = Float.NaN
    private var settledClearancePx = Float.NaN

    /** True while a list runs under the bar, so the page no longer holds the strip back. */
    var passedUnder by mutableStateOf(false)
        private set

    /** The strip the page holds back right now, in pixels. */
    val heldBackPx: Int get() = if (passedUnder) 0 else clearancePx.value.roundToInt()

    fun pagePlaced(bottomPx: Float) {
        if (bottomPx == pageBottomPx && clearancePx.value == settledClearancePx) return
        pageBottomPx = bottomPx
        settle()
    }

    fun listPlaced(
        key: Any,
        bottomPx: Float,
    ) {
        if (listBottomsPx[key] == bottomPx && clearancePx.value == settledClearancePx) return
        listBottomsPx[key] = bottomPx
        settle()
    }

    fun listGone(key: Any) {
        listBottomsPx.remove(key)
        settle()
    }

    private fun settle() {
        settledClearancePx = clearancePx.value
        val foot = pageBottomPx - heldBackPx - FOOT_SLACK_PX
        passedUnder = !pageBottomPx.isNaN() && listBottomsPx.values.any { it >= foot }
    }

    @Composable
    fun clearance(): Dp = with(LocalDensity.current) { clearancePx.value.toDp() }

    private companion object {
        const val FOOT_SLACK_PX = 2f
    }
}

internal val LocalBottomBarSpace = staticCompositionLocalOf<BottomBarSpace?> { null }

/** The page under a floating bottom bar: reports its foot and holds the bar's strip back unless a list runs under it. */
internal fun Modifier.bottomBarPage(space: BottomBarSpace): Modifier =
    onGloballyPositioned { space.pagePlaced(it.bottomInWindow()) }
        .layout { measurable, constraints ->
            val heldBack = space.heldBackPx.coerceAtMost(constraints.maxHeight)
            val placeable = measurable.measure(constraints.offset(vertical = -heldBack))
            layout(placeable.width, constraints.constrainHeight(placeable.height + heldBack)) { placeable.place(0, 0) }
        }

/** A scrolling list that may run on under the floating bottom bar when it reaches the page's foot. */
@Composable
internal fun Modifier.passesUnderBottomBar(): Modifier {
    val space = LocalBottomBarSpace.current ?: return this
    val key = remember { Any() }
    DisposableEffect(space, key) { onDispose { space.listGone(key) } }
    return onGloballyPositioned { space.listPlaced(key, it.bottomInWindow()) }
}

/** How far content drawn at the page's foot must rise to stay above the floating bottom bar. */
@Composable
internal fun bottomBarOverlap(): Dp {
    val space = LocalBottomBarSpace.current ?: return 0.dp
    return if (space.passedUnder) space.clearance() else 0.dp
}

private fun LayoutCoordinates.bottomInWindow(): Float = positionInWindow().y + size.height
