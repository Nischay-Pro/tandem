@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.app

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveAccountSummary
import app.tandemforactual.ui.core.state.LocalRouteLazyListState
import app.tandemforactual.ui.core.state.LocalRouteScrollState
import app.tandemforactual.ui.core.state.TransactionItem
import app.tandemforactual.ui.design.feedback.EmptyState
import app.tandemforactual.ui.design.templates.LocalBottomBarSpace
import app.tandemforactual.ui.design.theme.TandemLayout
import app.tandemforactual.ui.design.theme.WindowWidthClass
import app.tandemforactual.ui.design.theme.tandemFadeThroughEnter
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.design.theme.tandemReduceMotion

/** Whether a list and its detail fit side by side in the space they share. */
internal fun usesListDetailPanes(containerWidthDp: Float): Boolean =
    containerWidthDp >= TandemLayout.listPaneWidth.value + TandemLayout.minDetailPaneWidth.value

/** The list pane widens once the space the panes share reaches Expanded width itself. */
internal fun listPaneWidth(containerWidthDp: Float): Dp =
    if (WindowWidthClass.of(containerWidthDp) >= WindowWidthClass.EXPANDED) TandemLayout.wideListPaneWidth else TandemLayout.listPaneWidth

/** A hinge that splits the window, in window pixels, reported while a foldable is half open like a book. */
data class WindowHinge(
    val left: Float,
    val right: Float,
)

internal val LocalWindowHinge = staticCompositionLocalOf<WindowHinge?> { null }

internal const val MIN_PANE_WIDTH_DP = 280f

/**
 * The list pane's width and the gap to leave, in dp, so the panes meet at the hinge; null when the hinge isn't usable.
 * The left half is measured from the window edge, so a rail beside the panes counts toward it.
 */
internal fun hingeSplit(
    hinge: WindowHinge?,
    containerLeftPx: Float,
    containerWidthPx: Float,
    density: Float,
): Pair<Float, Float>? {
    if (hinge == null || density <= 0f) return null
    val listWidth = (hinge.left - containerLeftPx) / density
    val detailWidth = (containerLeftPx + containerWidthPx - hinge.right) / density
    if (hinge.left / density < MIN_PANE_WIDTH_DP || listWidth <= 0f || detailWidth < MIN_PANE_WIDTH_DP) return null
    return listWidth to (hinge.right - hinge.left) / density
}

/** Whether [ListDetailPanes] shows both panes in a container at [containerLeftPx] that is [containerWidthPx] wide. */
internal fun showsListDetailPanes(
    hinge: WindowHinge?,
    containerLeftPx: Float,
    containerWidthPx: Float,
    density: Float,
): Boolean =
    hingeSplit(hinge, containerLeftPx, containerWidthPx, density) != null ||
        (density > 0f && usesListDetailPanes(containerWidthPx / density))

/** The page a list route pushes for its open item when only the list fits. */
internal fun AppRoute.listDetailPage(): AppRoute? =
    when (this) {
        AppRoute.ACCOUNTS -> AppRoute.ACCOUNT_DETAIL
        AppRoute.ACTIVITY -> AppRoute.TRANSACTION_DETAIL
        else -> null
    }

internal fun accountDetailKey(
    state: AppState,
    liveAccounts: List<LiveAccountSummary>,
): String? = state.selectedAccountId.takeIf { selected -> liveAccounts.any { it.id == selected } }

internal fun activityDetailKey(
    state: AppState,
    liveActivityTransactions: List<TransactionItem>,
): String? =
    state.selectedTransactionRecordId.takeIf { selected ->
        selected.isNotBlank() && liveActivityTransactions.any { it.recordId == selected }
    }

internal enum class ListDetailChange { SHOW_PAGE, SHOW_PANE }

/**
 * How the back stack follows the window so the open item stays open: a detail page above its list folds back into the
 * pane once both fit, and an item open in the pane becomes a page when the window narrows to the list alone.
 */
internal fun listDetailChange(
    routes: List<AppRoute>,
    panes: Boolean,
    panesJustChanged: Boolean,
    detailOpen: (list: AppRoute) -> Boolean,
): ListDetailChange? {
    val top = routes.lastOrNull() ?: return null
    return when {
        panes -> {
            ListDetailChange.SHOW_PANE.takeIf {
                val list = routes.getOrNull(routes.lastIndex - 1)
                list != null && list.listDetailPage() == top && detailOpen(list)
            }
        }

        panesJustChanged -> {
            ListDetailChange.SHOW_PAGE.takeIf { top.listDetailPage() != null && detailOpen(top) }
        }

        else -> {
            null
        }
    }
}

/** Reports a [ListDetailChange] whenever [routes] or the panes fitting in [bounds] (window pixels) call for one. */
@Composable
internal fun ListDetailContinuityEffect(
    bounds: Rect?,
    routes: List<AppRoute>,
    detailOpen: (list: AppRoute) -> Boolean,
    onChange: (ListDetailChange) -> Unit,
) {
    val hinge = LocalWindowHinge.current
    val density = LocalDensity.current.density
    val panes = bounds?.takeIf { it.width > 0f }?.let { showsListDetailPanes(hinge, it.left, it.width, density) }
    val lastPanes = remember { mutableStateOf<Boolean?>(null) }
    val currentDetailOpen by rememberUpdatedState(detailOpen)
    val currentOnChange by rememberUpdatedState(onChange)
    LaunchedEffect(panes, routes) {
        if (panes == null) return@LaunchedEffect
        val justChanged = lastPanes.value.let { it != null && it != panes }
        lastPanes.value = panes
        listDetailChange(routes, panes, justChanged, currentDetailOpen)?.let(currentOnChange)
    }
}

/**
 * Shows [list] beside [detail] when there's room, and [list] alone otherwise. [detailKey] scopes the detail's scroll
 * position so each item opens at its top; a null key shows [emptyTitle] instead.
 */
@Composable
internal fun ListDetailPanes(
    detailKey: String?,
    emptyTitle: String,
    emptyMessage: String,
    list: @Composable (detailInPane: Boolean) -> Unit,
    detail: @Composable () -> Unit,
) {
    val hinge = LocalWindowHinge.current
    val density = LocalDensity.current.density
    var containerLeft by remember { mutableFloatStateOf(0f) }
    BoxWithConstraints(Modifier.fillMaxSize().onGloballyPositioned { containerLeft = it.positionInWindow().x }) {
        val width = maxWidth.value
        val split = hingeSplit(hinge, containerLeft, width * density, density)
        if (!showsListDetailPanes(hinge, containerLeft, width * density, density)) {
            list(false)
            return@BoxWithConstraints
        }
        CompositionLocalProvider(LocalBottomBarSpace provides null) {
            SideBySidePanes(width, split, list = { list(true) }) {
                key(detailKey) {
                    FadeThroughIn {
                        if (detailKey == null) {
                            EmptyState(emptyTitle, emptyMessage)
                        } else {
                            CompositionLocalProvider(
                                LocalRouteScrollState provides rememberScrollState(),
                                LocalRouteLazyListState provides rememberLazyListState(),
                            ) { detail() }
                        }
                    }
                }
            }
        }
    }
}

/** The list at its width, then the hinge gap or a draggable divider, then the detail in the rest. */
@Composable
private fun SideBySidePanes(
    containerWidthDp: Float,
    split: Pair<Float, Float>?,
    list: @Composable () -> Unit,
    detail: @Composable () -> Unit,
) {
    val saved = LocalListPaneFraction.current ?: remember { mutableStateOf<Float?>(null) }
    val dragging = remember { mutableStateOf<Float?>(null) }
    val settled = split?.first ?: resizedListPaneWidth(saved.value, containerWidthDp)
    val currentSettled = rememberUpdatedState(settled)
    val gapDp = split?.second ?: 1f
    val border = tandemPalette.border
    Layout(
        content = {
            Box { list() }
            Box(if (split == null) Modifier.background(border) else Modifier)
            Box { detail() }
            if (split == null) {
                PaneDivider(settled, containerWidthDp, onDrag = { dragging.value = it }) { width ->
                    saved.value = listPaneFraction(width, containerWidthDp)
                    dragging.value = null
                }
            }
        },
        modifier = Modifier.fillMaxSize(),
    ) { measurables, constraints ->
        val width = constraints.maxWidth
        val height = constraints.maxHeight
        val listPx = (dragging.value ?: currentSettled.value).dp.roundToPx().coerceIn(0, width)
        val gapPx = gapDp.dp.roundToPx()
        val handlePx = PANE_HANDLE_WIDTH.roundToPx()
        val placeables =
            listOf(listPx, gapPx, (width - listPx - gapPx).coerceAtLeast(0), handlePx)
                .zip(measurables) { paneWidth, measurable -> measurable.measure(Constraints.fixed(paneWidth, height)) }
        val starts = listOf(0, listPx, listPx + gapPx, listPx + gapPx / 2 - handlePx / 2)
        layout(width, height) {
            placeables.forEachIndexed { index, placeable -> placeable.placeRelative(starts[index], 0) }
        }
    }
}

/** Brings a newly chosen detail in with a fade through, settling from slightly smaller, instead of swapping it in place. */
@Composable
private fun FadeThroughIn(content: @Composable () -> Unit) {
    val shown = remember { MutableTransitionState(false).apply { targetState = true } }
    AnimatedVisibility(
        visibleState = shown,
        modifier = Modifier.fillMaxSize(),
        enter = tandemFadeThroughEnter(tandemReduceMotion),
        exit = ExitTransition.None,
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { content() }
    }
}
