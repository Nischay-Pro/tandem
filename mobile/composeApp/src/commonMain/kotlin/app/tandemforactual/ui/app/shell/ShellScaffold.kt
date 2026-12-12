@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.app.shell

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.exclude
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.app.BottomNavigation
import app.tandemforactual.ui.app.LocalListPaneFraction
import app.tandemforactual.ui.app.SideNavigationRail
import app.tandemforactual.ui.app.navigationRoutes
import app.tandemforactual.ui.app.navigationTabs
import app.tandemforactual.ui.app.showsBottomNavigation
import app.tandemforactual.ui.app.sideRailWidth
import app.tandemforactual.ui.core.keyboard.TypingState
import app.tandemforactual.ui.core.keyboard.shortcutTable
import app.tandemforactual.ui.core.platform.keyboardFloating
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.Workspace
import app.tandemforactual.ui.core.state.WorkspaceLayout
import app.tandemforactual.ui.core.state.isSetupRoute
import app.tandemforactual.ui.core.state.isTab
import app.tandemforactual.ui.design.templates.ScrimmedBottomBar
import app.tandemforactual.ui.design.templates.appBackgroundBrush
import app.tandemforactual.ui.design.theme.TandemMotion
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.design.theme.tandemBottomBarEnter
import app.tandemforactual.ui.design.theme.tandemBottomBarExit
import app.tandemforactual.ui.design.theme.tandemFadeEnter
import app.tandemforactual.ui.design.theme.tandemFadeExit
import app.tandemforactual.ui.design.theme.tandemMotionSpec
import app.tandemforactual.ui.design.theme.tandemPalette

/** Which tab shell, header, rail and workspace panes the scaffold shows in this composition. */
internal class ShellLayout(
    val tabShellRoute: AppRoute?,
    val shellHeaderRoute: AppRoute,
    val workspaceLayout: WorkspaceLayout,
    val workspaceActive: Boolean,
    val workspacePanes: List<AppRoute>,
    val showRail: Boolean,
    val imeVisible: Boolean,
) {
    val stationaryTabShell = tabShellRoute != null
}

/** The window-filling scaffold: keyboard shortcuts, the side rail, and the header, routes and bottom bar column. */
@Composable
internal fun ShellScaffold(
    chrome: ShellChromeState,
    typing: TypingState,
) {
    val ctx = chrome.ctx
    val state = ctx.state
    val layout = shellLayout(chrome)
    val shortcutsEnabled = layout.tabShellRoute != null && state.selectedBudgetId.isNotBlank() && !ctx.contentLocked
    val rootFocus = remember { FocusRequester() }
    val focusShell = shortcutsEnabled && !ctx.transactionSheetActive
    LaunchedEffect(focusShell) { if (focusShell) runCatching { rootFocus.requestFocus() } }
    val tabs = navigationTabs(state.interfaceMode)
    val tabRoutes = tabs.map { it.first }
    val shortcuts = remember(tabs) { shortcutTable(tabs.map { it.second }) }
    ShellKeyboardCommands(ctx, shortcutsEnabled, shortcuts, tabRoutes)
    ShellStatementPicker(ctx)
    LaunchedEffect(ctx.contentLocked) {
        if (ctx.contentLocked && ctx.shell.transactionSheetClosing) ctx.shell.finishTransactionSheetClose()
    }
    Box(
        modifier =
            Modifier
                .fillMaxSize()
                .then(if (ctx.contentLocked) Modifier else Modifier.shellKeyboard(ctx, shortcutsEnabled, shortcuts, tabRoutes, typing))
                .focusRequester(rootFocus)
                .focusable()
                .background(appBackgroundBrush(state.backgroundStyle, tandemPalette, state.theme == ThemeMode.PURE_BLACK)),
    ) {
        if (ctx.contentLocked) return@Box
        val railWidth = sideRailWidth(LocalDensity.current.fontScale)
        val railInset by animateDpAsState(
            if (layout.showRail) railWidth else 0.dp,
            tandemMotionSpec(ctx.reduceMotion, TandemMotion.ROUTE_MILLIS),
            label = "tandem-rail-inset",
        )
        ShellRail(chrome, layout, Modifier.align(Alignment.CenterStart))
        Column(
            Modifier
                .fillMaxSize()
                .padding(start = railInset)
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                .then(rememberShellFileDrop(ctx)),
        ) {
            ShellTopChrome(chrome, layout)
            ShellTopNotice(chrome, layout)
            CompositionLocalProvider(LocalListPaneFraction provides state.listPaneFractionState) { ShellRouteArea(chrome, layout) }
        }
    }
}

@Composable
private fun shellLayout(chrome: ShellChromeState): ShellLayout {
    val ctx = chrome.ctx
    val state = ctx.state
    val route = ctx.route
    val imeVisible = WindowInsets.ime.getBottom(LocalDensity.current) > 0 && !keyboardFloating()
    val backTargetTab =
        ctx.shell.backPreviewRoute
            ?.route
            ?.takeIf { it.isTab(state.interfaceMode) }
    val tabShellRoute =
        route.takeIf { it.isTab(state.interfaceMode) }
            ?: backTargetTab
            ?: ctx.backStack
                .dropLast(1)
                .lastOrNull { it.route.isTab(state.interfaceMode) }
                ?.route
    val shellHeaderRoute =
        when {
            backTargetTab != null -> backTargetTab
            ctx.transactionSheetActive -> ctx.transactionSheetBaseEntry?.route ?: route
            else -> route
        }
    val workspaceLayout =
        if (chrome.useRail && state.selectedBudgetId.isNotBlank()) {
            state.workspace.effective(chrome.window.contentWidthDp, chrome.window.heightDp)
        } else {
            WorkspaceLayout.SINGLE
        }
    val workspaceTabs = navigationRoutes(state.interfaceMode)
    val workspaceActive =
        workspaceLayout != WorkspaceLayout.SINGLE &&
            tabShellRoute != null &&
            tabShellRoute in workspaceTabs &&
            ctx.backStack.all { it.route.opensInWorkspacePane() } &&
            !ctx.transactionSheetActive &&
            (ctx.shell.backGestureProgress == 0f || !route.isTab(state.interfaceMode))
    val workspacePanes = state.workspace.panesFor(workspaceLayout.paneCount, tabShellRoute ?: route, workspaceTabs)
    val behindFloatingEditor = ctx.transactionSheetActive && chrome.window.floatsEditors
    val showRail =
        chrome.useRail &&
            tabShellRoute != null &&
            ((if (behindFloatingEditor) ctx.backgroundRouteEntry.route else route).showsBottomNavigation() || workspaceActive) &&
            (!ctx.transactionSheetActive || behindFloatingEditor)
    return ShellLayout(tabShellRoute, shellHeaderRoute, workspaceLayout, workspaceActive, workspacePanes, showRail, imeVisible)
}

@Composable
private fun ShellRail(
    chrome: ShellChromeState,
    layout: ShellLayout,
    modifier: Modifier,
) {
    val ctx = chrome.ctx
    var lastSelected by remember { mutableStateOf(layout.tabShellRoute) }
    SideEffect { if (layout.showRail) lastSelected = layout.tabShellRoute }
    val selected = (if (layout.showRail) layout.tabShellRoute else lastSelected) ?: return
    androidx.compose.animation.AnimatedVisibility(
        visible = layout.showRail,
        modifier = modifier,
        enter = tandemFadeEnter(ctx.reduceMotion, TandemMotion.CROSSFADE_MILLIS),
        exit = tandemFadeExit(ctx.reduceMotion, TandemMotion.CROSSFADE_MILLIS),
    ) {
        ShellRailContent(chrome, layout, selected)
    }
}

@Composable
private fun ShellRailContent(
    chrome: ShellChromeState,
    layout: ShellLayout,
    selected: AppRoute,
) {
    val ctx = chrome.ctx
    val state = ctx.state
    val workspacePanes = layout.workspacePanes
    val focusedPane = layout.tabShellRoute?.let(workspacePanes::indexOf) ?: -1
    SideNavigationRail(
        selected = selected,
        selectTab = { tab ->
            if (layout.workspaceActive && tab !in workspacePanes && focusedPane >= 0) {
                state.workspace = state.workspace.place(tab, focusedPane, workspacePanes)
                ctx.navigator.selectTabRoot(tab)
            } else if (layout.workspaceActive) {
                ctx.navigator.selectTabRoot(tab)
            } else {
                ctx.navigation.selectTab(tab)
            }
        },
        layouts =
            if (state.selectedBudgetId.isNotBlank()) {
                WorkspaceLayout.entries.filter { it.fits(chrome.window.contentWidthDp, chrome.window.heightDp) }
            } else {
                emptyList()
            },
        layout = layout.workspaceLayout,
        onLayout = { selectedLayout -> state.workspace = Workspace(selectedLayout, workspacePanes) },
        onOpenMenu = if (state.selectedBudgetId.isNotBlank()) ({ state.menuOpen = true }) else null,
    )
}

/** Whether the floating bottom tab bar shows: on tab shell screens that keep it, and never over the keyboard. */
internal fun ShellChromeState.bottomBarShown(layout: ShellLayout): Boolean =
    layout.tabShellRoute != null &&
        !useRail &&
        ctx.backgroundRouteEntry.route.showsBottomNavigation() &&
        !layout.imeVisible

/** The bottom tab bar, floating over the foot of the routes and sliding away on screens without it. */
@Composable
internal fun ShellBottomBar(
    chrome: ShellChromeState,
    layout: ShellLayout,
    modifier: Modifier,
) {
    val tabShellRoute = layout.tabShellRoute
    val reduceMotion = chrome.ctx.reduceMotion
    if (tabShellRoute != null && !chrome.useRail) {
        androidx.compose.animation.AnimatedVisibility(
            visible = chrome.bottomBarShown(layout),
            modifier = modifier.fillMaxWidth(),
            enter = tandemBottomBarEnter(reduceMotion),
            exit = tandemBottomBarExit(reduceMotion),
        ) {
            ScrimmedBottomBar(
                insets = bottomBarInsets(),
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .onSizeChanged { chrome.ctx.shell.bottomBarHeightPx = it.height.toFloat() },
            ) {
                BottomNavigation(
                    tabShellRoute,
                    chrome.ctx.navigation.selectTab,
                )
            }
        }
    }
}

/** The system bar under the floating bar, kept while the keyboard opens so the bar doesn't jump as it leaves. */
@Composable
private fun bottomBarInsets(): WindowInsets =
    WindowInsets.navigationBars
        .union(WindowInsets.safeDrawing.exclude(WindowInsets.ime))
        .only(WindowInsetsSides.Bottom)

/** Screens opened from a workspace pane stay in that pane; sign-in, budget switching and setup flows take the window. */
internal fun AppRoute.opensInWorkspacePane(): Boolean =
    !isSetupRoute() && this != AppRoute.STARTUP && this != AppRoute.SWITCH_BUDGET && this != AppRoute.HOME_LAYOUT
