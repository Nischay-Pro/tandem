@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.design.templates

import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.ScrollableDefaults
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.design.buttons.TandemBackButton
import app.tandemforactual.ui.design.rows.LocalShortRows
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.currentWindowSizeInfo
import app.tandemforactual.ui.design.theme.keyboardCrampsPage

/** The free height, at normal text size, under which a field and the tallest result row can't sit one above the other. */
private val STACKED_SEARCH_HEIGHT = 144.dp

/** How wide the free room must be for the results to go beside the field. */
private val BESIDE_SEARCH_WIDTH = 440.dp

private const val BESIDE_FIELD_SHARE = 0.42f

/** Whether a page makes room for its results: its search field is being typed into in a low window. */
@Composable
internal fun searchPageCompacts(fieldFocused: Boolean): Boolean = fieldFocused && keyboardCrampsPage()

/**
 * Where a page's search field stands while it scrolls with the results, as in a tall window: [side] is the field's padding
 * in a page that wide, [top] its place, and the results leave room of [fieldHeight] for it with [SearchFieldRoom]. A drag
 * on the field moves [scroll], as one anywhere else on the page does, and [scrollToStart] brings the field back into view.
 */
internal class SearchFieldSlot(
    val scroll: ScrollableState,
    val scrollToStart: suspend () -> Unit,
    val side: (Dp) -> Dp,
) {
    var fieldHeight by mutableIntStateOf(0)
    var pageTop by mutableFloatStateOf(0f)
    var roomTop by mutableStateOf<Float?>(null)
    var top: () -> Int? = { null }
}

@Composable
internal fun SearchFieldRoom(
    slot: SearchFieldSlot,
    modifier: Modifier = Modifier,
) {
    // A layout of its own, so that it counts as placed and reports where it is.
    Layout(modifier) { _, constraints -> layout(constraints.maxWidth, slot.fieldHeight) {} }
}

/**
 * Puts [results] under [field], or beside it while [compact] and the free height can't hold both, or over them at the place
 * [slot] names. Each stays where it is in the composition, so the field keeps its focus and text as the keyboard opens and
 * closes and as the window turns.
 */
@Composable
internal fun FieldAndResults(
    compact: Boolean,
    spacing: Dp,
    modifier: Modifier = Modifier,
    slot: SearchFieldSlot? = null,
    field: @Composable () -> Unit,
    results: @Composable () -> Unit,
) {
    val fontScale = LocalDensity.current.fontScale
    Layout(contents = listOf(field, results), modifier = modifier) { (fieldParts, resultParts), constraints ->
        val gap = (if (compact) TandemSpacing.extraSmall else spacing).roundToPx()
        val width = constraints.maxWidth
        val height = constraints.maxHeight
        if (slot != null) {
            val side = slot.side(width.toDp()).roundToPx()
            val over = fieldParts.single().measure(Constraints.fixedWidth(width - side * 2))
            slot.fieldHeight = over.height
            val page = resultParts.single().measure(constraints)
            return@Layout layout(page.width, page.height) {
                page.place(0, 0)
                over.placeRelative(side, slot.top() ?: -over.height)
            }
        }
        val beside =
            compact && height < (STACKED_SEARCH_HEIGHT * fontScale).roundToPx() && width >= BESIDE_SEARCH_WIDTH.roundToPx()
        val fieldWidth = if (beside) (width * BESIDE_FIELD_SHARE).toInt() else width
        // A list short enough to need no search has no field.
        val fieldPlaced = fieldParts.firstOrNull()?.measure(Constraints(fieldWidth, fieldWidth, 0, height))
        val fieldHeight = fieldPlaced?.height ?: 0
        val sideBySide = beside && fieldPlaced != null
        // Under the field a low window has height for barely one result, so the gap is only an edge.
        val under = if (compact) TandemSpacing.xxSmall.roundToPx() else gap
        val below = if (sideBySide || fieldPlaced == null) 0 else fieldHeight + under
        val resultWidth = if (sideBySide) width - fieldWidth - gap else width
        val room = if (constraints.hasBoundedHeight) (height - below).coerceAtLeast(0) else height
        val resultPlaced = resultParts.single().measure(Constraints(resultWidth, resultWidth, 0, room))
        val used = maxOf(fieldHeight, below + resultPlaced.height)
        layout(width, used.coerceIn(constraints.minHeight, height)) {
            resultPlaced.placeRelative(width - resultWidth, below)
            // Placed last, so that rows reaching past their column don't take touches meant for the field's buttons.
            fieldPlaced?.placeRelative(0, 0)
        }
    }
}

/**
 * A full page's search [field] with its [results], no wider than [contentWidth]. While [compact] the page's title bar goes
 * away and the field takes its place, with the back arrow beside it and [compactEnd] after it. With a [scrollingSlot], in a
 * tall window the results fill the page and the field scrolls with them; they then pad themselves.
 */
@Composable
internal fun SearchPage(
    compact: Boolean,
    onFocusChange: (Boolean) -> Unit,
    field: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    contentWidth: Dp = Dp.Infinity,
    scrollingSlot: SearchFieldSlot? = null,
    query: String = "",
    compactEnd: @Composable () -> Unit = {},
    results: @Composable ColumnScope.() -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val slot = scrollingSlot?.takeUnless { currentWindowSizeInfo().compactHeight }
    KeepsSearchInView(scrollingSlot?.scroll, slot, query, focused)
    val onFieldFocus = { has: Boolean ->
        focused = has
        onFocusChange(has)
    }
    val vertical = if (compact) TandemSpacing.xxSmall else TandemSpacing.medium
    val spacing = if (compact) TandemSpacing.extraSmall else TandemSpacing.medium
    val framed =
        if (slot == null) {
            Modifier
                .widthIn(max = contentWidth)
                .fillMaxSize()
                .padding(horizontal = TandemSpacing.screen)
                .padding(top = vertical, bottom = if (compact) 0.dp else vertical)
        } else {
            Modifier
                .fillMaxSize()
                .clipToBounds()
                .onPlaced { slot.pageTop = it.positionInRoot().y }
                .onGloballyPositioned { slot.pageTop = it.positionInRoot().y }
        }
    Box(if (slot == null) modifier.fillMaxSize().imePadding() else modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        FieldAndResults(
            compact,
            spacing,
            framed,
            slot,
            field = {
                Box(if (slot == null) Modifier else Modifier.scrollsPage(slot.scroll), propagateMinConstraints = true) {
                    SearchPageRow(compact, onFieldFocus, compactEnd, field)
                }
            },
        ) {
            // The page's padding and gap already stand between a pinned field and the first result.
            val top = if (slot == null) 0.dp else LocalPageTopPadding.current
            CompositionLocalProvider(LocalPageTopPadding provides top, LocalShortRows provides compact) {
                Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(spacing)) { results() }
            }
        }
    }
}

/**
 * The field isn't part of what scrolls, so typing can't bring it into view by itself: this does, when a letter is typed.
 * A page at its start also stays there as the window changes size; one scrolled on keeps its place.
 */
@Composable
private fun KeepsSearchInView(
    scroll: ScrollableState?,
    slot: SearchFieldSlot?,
    query: String,
    focused: Boolean,
) {
    val window = currentWindowSizeInfo()
    val size = window.widthDp to window.heightDp
    // Read before the page is laid out in its new size.
    val wasAtStart = remember(size) { Snapshot.withoutReadObservation { scroll?.canScrollBackward != true } }
    var shownSize by remember { mutableStateOf(size) }
    LaunchedEffect(size) {
        if (size == shownSize) return@LaunchedEffect
        shownSize = size
        if (wasAtStart) slot?.bringIntoView()
    }
    LaunchedEffect(query) {
        if (focused) slot?.bringIntoView()
    }
}

/** Scrolls back to the field if it isn't wholly in view, leaving a drag or fling alone. */
private suspend fun SearchFieldSlot.bringIntoView() {
    // The page is laid out by the next frame.
    withFrameNanos { }
    val place = top()
    if (!scroll.isScrollInProgress && (place == null || place < 0)) scrollToStart()
}

/** A field drawn over its page lies outside the page's scrolling, so a drag that starts on it is handed to [state]. */
@Composable
private fun Modifier.scrollsPage(state: ScrollableState): Modifier {
    val reverse = ScrollableDefaults.reverseDirection(LocalLayoutDirection.current, Orientation.Vertical, false)
    return scrollable(state, Orientation.Vertical, reverseDirection = reverse)
}

/**
 * Holds a full page's search [field]. While [compact] the page's title bar goes away and the field takes its place, with the
 * back arrow beside it and [compactEnd] after it.
 */
@Composable
private fun SearchPageRow(
    compact: Boolean,
    onFocusChange: (Boolean) -> Unit,
    compactEnd: @Composable () -> Unit,
    field: @Composable () -> Unit,
) {
    val host = LocalSearchPageHost.current
    DisposableEffect(host, compact) {
        if (compact) host?.hidesHeader?.value = true
        onDispose { if (compact) host?.hidesHeader?.value = false }
    }
    // The field stays in the same place in both forms; moving it would drop its focus as the keyboard opens.
    Row(horizontalArrangement = Arrangement.spacedBy(TandemSpacing.small), verticalAlignment = Alignment.CenterVertically) {
        val back = host?.onBack
        if (compact && back != null) TandemBackButton(onClick = back)
        Box(Modifier.weight(1f).onFocusChanged { onFocusChange(it.hasFocus) }) { field() }
        if (compact) compactEnd()
    }
}
