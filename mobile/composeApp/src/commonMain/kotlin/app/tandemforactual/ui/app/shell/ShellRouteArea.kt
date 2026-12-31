@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.app.shell

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.toSize
import app.tandemforactual.ui.app.ListDetailContinuityEffect
import app.tandemforactual.ui.app.WorkspacePanes
import app.tandemforactual.ui.app.isFullScreen
import app.tandemforactual.ui.app.isTransactionForm
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppRouteEntry
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.InterfaceMode
import app.tandemforactual.ui.core.state.decodeAppTabBackStacks
import app.tandemforactual.ui.core.state.isTab
import app.tandemforactual.ui.design.sheets.TandemTaskSheet
import app.tandemforactual.ui.design.templates.appBackgroundBrush
import app.tandemforactual.ui.design.theme.TandemMotion
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.design.theme.tandemEdgeBackGesture
import app.tandemforactual.ui.design.theme.tandemMotionSpec
import app.tandemforactual.ui.design.theme.tandemPalette

/** The route viewport with its edge back gesture and the bottom bar floating over its foot. */
@Composable
internal fun ColumnScope.ShellRouteArea(
    chrome: ShellChromeState,
    layout: ShellLayout,
) {
    val ctx = chrome.ctx
    val routeTransitionInputBlockedState = rememberUpdatedState(ctx.shell.routeTransitionInputBlocked)
    val transitionInputModifier = Modifier.transitionInputBlocker(ctx.state, routeTransitionInputBlockedState)
    var routeBounds by remember { mutableStateOf<Rect?>(null) }
    if (!layout.workspaceActive) {
        ListDetailContinuityEffect(
            routeBounds,
            ctx.backStack.map { it.route },
            ctx.navigator::listDetailOpen,
            ctx.navigator::showListDetail,
        )
    }
    val barShown =
        animateFloatAsState(
            targetValue = if (chrome.bottomBarShown(layout)) 1f else 0f,
            animationSpec = tandemMotionSpec(ctx.reduceMotion, TandemMotion.ROUTE_MILLIS),
            label = "tandem-bottom-bar-clearance",
        )
    val barClearance = remember(ctx.shell) { derivedStateOf { barShown.value * ctx.shell.bottomBarHeightPx } }
    Box(
        modifier =
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .consumeWindowInsets(WindowInsets.safeDrawing.only(WindowInsetsSides.Top))
                .onGloballyPositioned { routeBounds = Rect(it.positionInWindow(), it.size.toSize()) }
                .clipToBounds()
                .then(transitionInputModifier)
                .tandemEdgeBackGesture(
                    ctx.backStack.size > 1 && !ctx.transactionSheetActive,
                    ctx.navigator::handleBack,
                    ctx.navigator::updateBackGesture,
                ),
    ) {
        CompositionLocalProvider(LocalShellBarClearance provides barClearance) {
            if (layout.workspaceActive) {
                ShellWorkspace(chrome, layout)
            } else {
                ShellRouteTransitions(chrome, layout)
            }
        }
        ShellBottomBar(chrome, layout, Modifier.align(Alignment.BottomCenter))
    }
}

/**
 * The workspace panes. Each shows the top of its tab's stack, so a screen opened from a pane stays in that pane and
 * slides in there; touching another pane brings back that tab's own stack.
 */
@Composable
private fun ShellWorkspace(
    chrome: ShellChromeState,
    layout: ShellLayout,
) {
    val ctx = chrome.ctx
    val focused = layout.tabShellRoute ?: ctx.shellRouteEntry.route
    val savedStacks = remember(ctx.shell.savedTabBackStacks) { decodeAppTabBackStacks(ctx.shell.savedTabBackStacks) }
    val routeBackground = appBackgroundBrush(ctx.state.backgroundStyle, tandemPalette, ctx.state.theme == ThemeMode.PURE_BLACK)
    WorkspacePanes(
        layout.workspaceLayout,
        layout.workspacePanes,
        focused,
        onFocus = { if (it != focused) ctx.navigator.selectTab(it) },
    ) { paneRoute ->
        val entry =
            if (paneRoute == focused) {
                ctx.shellRouteEntry
            } else {
                savedStacks[paneRoute]?.lastOrNull { !it.route.isFullScreen() } ?: AppRouteEntry(paneRoute, -1L - paneRoute.ordinal)
            }
        AnimatedContent(
            targetState = entry,
            modifier = Modifier.weight(1f).fillMaxWidth().clipToBounds(),
            transitionSpec = { routeTransform(ctx.reduceMotion, ctx.shell, ctx.state.interfaceMode) },
            contentKey = { it.stateKey },
            label = "tandem-workspace-pane",
        ) { paneEntry ->
            Column(Modifier.fillMaxSize().background(routeBackground)) {
                ShellHeader(chrome, paneEntry.route, chrome.isScrolled(paneEntry))
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    ShellRoute(chrome, paneEntry, Modifier.fillMaxSize(), true, false)
                }
            }
        }
    }
}

/** How much of the routes' foot the floating bottom bar covers right now, in pixels. */
internal val LocalShellBarClearance = staticCompositionLocalOf<State<Float>?> { null }

/** Counts pointer sequences and swallows touches while a route transition is still running. */
internal fun Modifier.transitionInputBlocker(
    state: AppState,
    routeTransitionInputBlockedState: State<Boolean>,
): Modifier =
    pointerInput(Unit) {
        awaitEachGesture {
            val down =
                awaitFirstDown(
                    requireUnconsumed = false,
                    pass = PointerEventPass.Initial,
                )
            state.pointerInputSequence += 1
            if (routeTransitionInputBlockedState.value) down.consume()
            do {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                if (routeTransitionInputBlockedState.value) {
                    event.changes.forEach { it.consume() }
                }
            } while (event.changes.any { it.pressed })
        }
    }

@Composable
private fun ShellRouteTransitions(
    chrome: ShellChromeState,
    layout: ShellLayout,
) {
    val ctx = chrome.ctx
    val shell = ctx.shell
    val routeBackground = appBackgroundBrush(ctx.state.backgroundStyle, tandemPalette, ctx.state.theme == ThemeMode.PURE_BLACK)
    val previewRoute = shell.backPreviewRoute?.takeIf { it != ctx.routeEntry }
    val gestureOnShell = !ctx.transactionSheetActive && ctx.fullScreenEntry == null
    if (gestureOnShell && shell.backGestureProgress > 0f && previewRoute != null) {
        ShellRoute(
            chrome,
            previewRoute,
            Modifier.fillMaxSize().backGesturePreview(shell).background(routeBackground),
            false,
            !layout.stationaryTabShell,
        )
    }
    AnimatedContent(
        targetState = ctx.backgroundRouteEntry,
        modifier = Modifier.fillMaxSize().clipToBounds(),
        transitionSpec = {
            if (ctx.transactionSheetActive) {
                EnterTransition.None togetherWith ExitTransition.None
            } else {
                routeTransform(ctx.reduceMotion, shell, ctx.state.interfaceMode)
            }
        },
        label = "tandem-screen-transition",
    ) { visibleEntry ->
        // Under the open form only the current page is drawn: it can change there, and no page may be drawn twice.
        if (!ctx.transactionSheetActive || visibleEntry == ctx.backgroundRouteEntry) {
            ShellRoute(
                chrome,
                visibleEntry,
                Modifier.fillMaxSize().backGestureOutgoing(shell, visibleEntry).background(routeBackground),
                true,
                !layout.stationaryTabShell,
            )
        }
    }
}

/** The page a back gesture reveals, easing in from its covered parallax position as the gesture runs. */
private fun Modifier.backGesturePreview(shell: AppShellState): Modifier =
    clearAndSetSemantics {}.graphicsLayer {
        val progress = shell.backGestureProgress
        translationX = -shell.backGestureDirection * size.width * TandemMotion.ROUTE_PARALLAX * (1f - progress)
        alpha = TandemMotion.ROUTE_COVERED_ALPHA + (1f - TandemMotion.ROUTE_COVERED_ALPHA) * progress
    }

/** Moves [entry] with the back gesture while it is the page being swiped away. */
internal fun Modifier.backGestureOutgoing(
    shell: AppShellState,
    entry: AppRouteEntry,
): Modifier =
    graphicsLayer {
        if (entry == shell.backGestureOutgoingEntry && shell.backGestureProgress > 0f) {
            translationX = shell.backGestureProgress * size.width * shell.backGestureDirection
        }
    }

private fun AnimatedContentTransitionScope<AppRouteEntry>.routeTransform(
    reduceMotion: Boolean,
    shell: AppShellState,
    mode: InterfaceMode,
): ContentTransform {
    val routeSlideSpec = tween<IntOffset>(TandemMotion.ROUTE_MILLIS, easing = TandemMotion.emphasizedEasing)
    val routeFadeSpec = tween<Float>(TandemMotion.ROUTE_MILLIS, easing = TandemMotion.emphasizedEasing)
    return when {
        reduceMotion ||
            shell.skipNextRouteTransition ||
            initialState.route == AppRoute.STARTUP ||
            targetState.route == AppRoute.STARTUP -> {
            EnterTransition.None togetherWith ExitTransition.None
        }

        initialState.route.isTab(mode) && targetState.route.isTab(mode) -> {
            (
                fadeIn(
                    tween(
                        TandemMotion.TAB_TRANSITION_MILLIS,
                        delayMillis = TandemMotion.TAB_EXIT_MILLIS,
                        easing = TandemMotion.emphasizedEasing,
                    ),
                ) +
                    scaleIn(
                        tween(
                            TandemMotion.TAB_TRANSITION_MILLIS,
                            delayMillis = TandemMotion.TAB_EXIT_MILLIS,
                            easing = TandemMotion.emphasizedEasing,
                        ),
                        initialScale = 0.97f,
                    )
            ) togetherWith
                fadeOut(
                    tween(TandemMotion.TAB_EXIT_MILLIS, easing = TandemMotion.exitEasing),
                ) using null
        }

        shell.routeTransitionDirection > 0f -> {
            slideInHorizontally(routeSlideSpec) { it } togetherWith
                (
                    slideOutHorizontally(routeSlideSpec) { -(it * TandemMotion.ROUTE_PARALLAX).toInt() } +
                        fadeOut(routeFadeSpec, targetAlpha = TandemMotion.ROUTE_COVERED_ALPHA)
                ) using null
        }

        shell.routeTransitionDirection < 0f -> {
            (
                (
                    slideInHorizontally(routeSlideSpec) { -(it * TandemMotion.ROUTE_PARALLAX).toInt() } +
                        fadeIn(routeFadeSpec, initialAlpha = TandemMotion.ROUTE_COVERED_ALPHA)
                ) togetherWith slideOutHorizontally(routeSlideSpec) { it } using null
            ).apply { targetContentZIndex = -1f }
        }

        else -> {
            EnterTransition.None togetherWith ExitTransition.None
        }
    }
}

/** The transaction editor, drawn over the whole app in its window. */
@Composable
internal fun TransactionTaskSheet(chrome: ShellChromeState) {
    val ctx = chrome.ctx
    val shell = ctx.shell
    val backStack = ctx.backStack
    val routeTransitionInputBlockedState = rememberUpdatedState(shell.routeTransitionInputBlocked)
    val transitionInputModifier = Modifier.transitionInputBlocker(ctx.state, routeTransitionInputBlockedState)
    TandemTaskSheet(
        visible = !shell.transactionSheetClosing,
        onDismissRequest = ctx.navigator::handleCurrentRouteBack,
        fullScreen = true,
        dismissOnBackPress = true,
        inWindow = true,
        onDismissed = shell::finishTransactionSheetClose,
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .clipToBounds()
                .then(transitionInputModifier)
                .then(rememberTransactionSheetFileDrop(ctx))
                .tandemEdgeBackGesture(
                    enabled = ctx.transactionSheetActive && backStack.size > 1,
                    onBack = ctx.navigator::handleCurrentRouteBack,
                    onBackProgress = ctx.navigator::updateBackGesture,
                ),
        ) {
            TransactionSheetPages(shell, ctx.routeEntry, ctx.reduceMotion, ctx.state.interfaceMode) { entry, modifier, current ->
                ShellRoute(chrome, entry, modifier, current, true, inSheet = true)
            }
        }
    }
}

/**
 * The transaction sheet's pages, pushed and popped with the same motion as the app's routes. The sheet's own entry
 * and exit carry the first page and the close, so neither slides; a back gesture from a page above the editor drags
 * that page off and reveals the one under it.
 */
@Composable
internal fun TransactionSheetPages(
    shell: AppShellState,
    entry: AppRouteEntry,
    reduceMotion: Boolean,
    mode: InterfaceMode,
    page: @Composable (entry: AppRouteEntry, modifier: Modifier, current: Boolean) -> Unit,
) {
    val sheetBackground = tandemPalette.background
    val preview = shell.backPreviewRoute
    val gestureInSheet = shell.backGestureOutgoingEntry?.route?.isTransactionForm() == false && shell.backGestureProgress > 0f
    if (gestureInSheet && preview != null && preview != entry) {
        page(preview, Modifier.fillMaxSize().backGesturePreview(shell).background(sheetBackground), false)
    }
    AnimatedContent(
        targetState = entry,
        modifier = Modifier.fillMaxSize(),
        transitionSpec = {
            if (shell.transactionSheetClosing) {
                EnterTransition.None togetherWith ExitTransition.None
            } else {
                routeTransform(reduceMotion, shell, mode)
            }
        },
        label = "tandem-task-sheet-content",
    ) { sheetEntry ->
        val gesture = if (sheetEntry.route.isTransactionForm()) Modifier else Modifier.backGestureOutgoing(shell, sheetEntry)
        page(sheetEntry, Modifier.fillMaxSize().then(gesture).background(sheetBackground), true)
    }
}

/** Pops the closing transaction sheet's routes once it has gone, or at once when a lock hides it mid-close. */
internal fun AppShellState.finishTransactionSheetClose() {
    routeTransitionDirection = 0f
    repeat(transactionSheetPopCount.coerceAtMost(backStack.size - 1)) {
        if (backStack.size > 1) backStack.removeAt(backStack.lastIndex)
    }
    transactionSheetClosing = false
    transactionSheetPopCount = 1
}
