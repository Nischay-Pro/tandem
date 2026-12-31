@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.app.shell

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.app.BottomNavigation
import app.tandemforactual.ui.app.FloatingActionClearance
import app.tandemforactual.ui.app.FloatingSyncAction
import app.tandemforactual.ui.app.FloatingTransactionAction
import app.tandemforactual.ui.app.LocalWindowHinge
import app.tandemforactual.ui.app.WindowHinge
import app.tandemforactual.ui.app.aboveDockedActions
import app.tandemforactual.ui.app.floatingActionsDocked
import app.tandemforactual.ui.app.footUnderFloatingAction
import app.tandemforactual.ui.app.isFullScreen
import app.tandemforactual.ui.app.showsBottomNavigation
import app.tandemforactual.ui.core.QUEUED_STATUS
import app.tandemforactual.ui.core.SENDING_STATUS
import app.tandemforactual.ui.core.security.LocalBackgroundBudgetKeyStore
import app.tandemforactual.ui.core.security.LocalDeviceAuthenticator
import app.tandemforactual.ui.core.security.LocalEncryptedBudgetVault
import app.tandemforactual.ui.core.session.LocalCrashReports
import app.tandemforactual.ui.core.session.LocalShareText
import app.tandemforactual.ui.core.session.planning.receiptPhotoVersions
import app.tandemforactual.ui.core.session.rememberBankIcon
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppRouteEntry
import app.tandemforactual.ui.core.state.LocalRouteLazyListState
import app.tandemforactual.ui.core.state.LocalRouteScrollState
import app.tandemforactual.ui.core.state.decodeAppTabBackStacks
import app.tandemforactual.ui.core.state.isTab
import app.tandemforactual.ui.core.state.routeContentStateKey
import app.tandemforactual.ui.core.state.shouldRenderStandaloneRouteHeader
import app.tandemforactual.ui.core.ui.LocalReceiptPhotoKeys
import app.tandemforactual.ui.core.ui.accountIconFor
import app.tandemforactual.ui.core.ui.categoryLeading
import app.tandemforactual.ui.core.ui.thesvgIconResourceForChoice
import app.tandemforactual.ui.design.rows.LocalRowLogos
import app.tandemforactual.ui.design.rows.ProvideRowJump
import app.tandemforactual.ui.design.rows.RowLogos
import app.tandemforactual.ui.design.rows.accountPhotoKey
import app.tandemforactual.ui.design.rows.decodeAccountPhoto
import app.tandemforactual.ui.design.templates.BottomBarSpace
import app.tandemforactual.ui.design.templates.DockedKeypad
import app.tandemforactual.ui.design.templates.LocalBottomBarSpace
import app.tandemforactual.ui.design.templates.LocalDockedKeypad
import app.tandemforactual.ui.design.templates.LocalFloatingActionClearance
import app.tandemforactual.ui.design.templates.bottomBarOverlap
import app.tandemforactual.ui.design.templates.bottomBarPage
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.tandemFloatingEnter
import app.tandemforactual.ui.design.theme.tandemFloatingExit
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.design.theme.tandemReduceMotion
import app.tandemforactual.ui.feature.auth.needsEncryptedBudgetUnlock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map

/** One route page with its remembered scroll position, optionally kept in the saveable state holder. */
@Composable
internal fun ShellRoute(
    chrome: ShellChromeState,
    visibleEntry: AppRouteEntry,
    pageModifier: Modifier,
    saveRouteState: Boolean,
    includeChrome: Boolean,
    inSheet: Boolean = false,
) {
    val ctx = chrome.ctx
    val state = ctx.state
    val shell = ctx.shell
    if (needsEncryptedBudgetUnlock(state, visibleEntry.route)) {
        Box(pageModifier.fillMaxSize().background(tandemPalette.background))
        return
    }
    val contentStateKey = routeContentStateKey(visibleEntry, state.selectedBudgetId)
    val routeScrollState =
        remember(contentStateKey) {
            shell.routeScrollStates.getOrPut(contentStateKey) {
                ScrollState(state.scrollPositions[contentStateKey] ?: 0)
            }
        }
    val routeLazyListState =
        remember(contentStateKey) {
            shell.routeLazyListStates.getOrPut(contentStateKey) {
                val (index, offset) = state.lazyScrollPositions[contentStateKey] ?: (0 to 0)
                LazyListState(index, offset)
            }
        }
    LaunchedEffect(contentStateKey, routeScrollState) {
        snapshotFlow { routeScrollState.value }.collect { state.scrollPositions[contentStateKey] = it }
    }
    LaunchedEffect(contentStateKey, routeLazyListState) {
        snapshotFlow {
            routeLazyListState.firstVisibleItemIndex to routeLazyListState.firstVisibleItemScrollOffset
        }.collect { state.lazyScrollPositions[contentStateKey] = it }
    }
    LaunchedEffect(contentStateKey, routeScrollState, routeLazyListState) {
        snapshotFlow { routeScrolled(routeScrollState, routeLazyListState) }.collect { shell.scrolledRoutes[contentStateKey] = it }
    }
    if (saveRouteState) RouteScrollCleanup(ctx, visibleEntry, contentStateKey, routeScrollState, routeLazyListState)
    val currentWindowHinge by ctx.env.windowHinge.collectAsState()
    val routeContent: @Composable () -> Unit = {
        ShellRouteContent(
            chrome,
            visibleEntry,
            pageModifier.then(routeSystemInsets(chrome, visibleEntry.route, includeChrome, inSheet)),
            includeChrome,
            routeScrollState,
            routeLazyListState,
            currentWindowHinge,
        )
    }
    if (saveRouteState) {
        ctx.saveableStateHolder.SaveableStateProvider(contentStateKey) { routeContent() }
    } else {
        routeContent()
    }
}

@Composable
private fun RouteScrollCleanup(
    ctx: ShellContext,
    visibleEntry: AppRouteEntry,
    contentStateKey: String,
    routeScrollState: ScrollState,
    routeLazyListState: LazyListState,
) {
    val state = ctx.state
    val shell = ctx.shell
    DisposableEffect(contentStateKey, routeScrollState, routeLazyListState) {
        onDispose {
            state.scrollPositions[contentStateKey] = routeScrollState.value
            state.lazyScrollPositions[contentStateKey] =
                routeLazyListState.firstVisibleItemIndex to routeLazyListState.firstVisibleItemScrollOffset
            val tabStackContainsRoute =
                decodeAppTabBackStacks(shell.savedTabBackStacks)
                    .values
                    .flatten()
                    .any { it.stateKey == visibleEntry.stateKey }
            if (!visibleEntry.route.isTab() &&
                shell.backStack.none { it.stateKey == visibleEntry.stateKey } &&
                !tabStackContainsRoute
            ) {
                state.scrollPositions.remove(contentStateKey)
                state.lazyScrollPositions.remove(contentStateKey)
                shell.routeLazyListStates.remove(contentStateKey)
            }
            shell.routeScrollStates.remove(contentStateKey)
            shell.scrolledRoutes.remove(contentStateKey)
        }
    }
}

@Composable
private fun ShellRouteContent(
    chrome: ShellChromeState,
    visibleEntry: AppRouteEntry,
    pageModifier: Modifier,
    includeChrome: Boolean,
    routeScrollState: ScrollState,
    routeLazyListState: LazyListState,
    currentWindowHinge: WindowHinge?,
) {
    val ctx = chrome.ctx
    val env = ctx.env
    val visibleRoute = visibleEntry.route
    val budgetId = ctx.state.selectedBudgetId
    val logos = rememberRowLogos(ctx)
    val receiptKeys by remember(budgetId, ctx.mobileSession.databaseGeneration) {
        ctx.mobileSession
            .receiptPhotoVersions(budgetId)
            .map { it.keys }
            .flowOn(Dispatchers.Default)
    }.collectAsState(emptySet())
    CompositionLocalProvider(
        LocalRouteScrollState provides routeScrollState,
        LocalRouteLazyListState provides routeLazyListState,
        LocalDeviceAuthenticator provides env.deviceAuthenticator,
        LocalEncryptedBudgetVault provides env.encryptedBudgetVault,
        LocalBackgroundBudgetKeyStore provides env.backgroundBudgetKeyStore,
        LocalCrashReports provides env.crashReports,
        LocalShareText provides env.onShareText,
        LocalWindowHinge provides currentWindowHinge,
        LocalRowLogos provides logos,
        LocalReceiptPhotoKeys provides receiptKeys,
    ) {
        ProvideRowJump(ctx.shell.rowJump) {
            ShellRoutePage(chrome, visibleEntry, pageModifier, includeChrome, routeScrollState, routeLazyListState)
        }
    }
}

@Composable
private fun rememberRowLogos(ctx: ShellContext): RowLogos {
    val matcher = ctx.shell.merchantIconMatcher
    val bankLinks = ctx.mobileSession.banking.linkedAccountsForBudget(ctx.state.selectedBudgetId)
    val bankIds = remember(bankLinks) { bankLinks.mapNotNull { link -> link.bankId?.let { link.name to it } }.toMap() }
    val downloadBankIcons = ctx.state.bankIconsEnabled
    val pickedIcons = ctx.mobileSession.planning.accountIcons
    val liveAccounts = ctx.shell.liveAccounts
    val iconsByName =
        remember(pickedIcons, liveAccounts) {
            liveAccounts.mapNotNull { account -> accountIconFor(pickedIcons[account.id])?.let { account.name to it } }.toMap()
        }
    val iconArtworksByName =
        remember(pickedIcons, liveAccounts) {
            liveAccounts.mapNotNull { account -> thesvgIconResourceForChoice(pickedIcons[account.id])?.let { account.name to it } }.toMap()
        }
    val photos = ctx.state.accountPhotos
    val budgetId = ctx.state.selectedBudgetId
    val photosByName =
        remember(photos, liveAccounts, budgetId) {
            liveAccounts
                .mapNotNull { account ->
                    photos[accountPhotoKey(budgetId, account.id)]?.let(::decodeAccountPhoto)?.let {
                        account.name to
                            it
                    }
                }.toMap()
        }
    return remember(matcher, bankIds, downloadBankIcons, iconsByName, iconArtworksByName, photosByName) {
        RowLogos(
            payee = { matcher?.iconFor(it) },
            account = { matcher?.accountIconFor(it) },
            bankIcon = { name -> rememberBankIcon(bankIds[name], downloadBankIcons) },
            bySlug = { matcher?.iconForSlug(it) },
            chosenIcon = { iconsByName[it] },
            chosenArtwork = { iconArtworksByName[it] },
            photo = { photosByName[it] },
            categoryLeading = { id, name -> ctx.state.categoryLeading(id, name) },
        )
    }
}

/** The route's header when it brings its own, its screen with floating buttons, and the inline tab bar. */
@Composable
private fun ShellRoutePage(
    chrome: ShellChromeState,
    visibleEntry: AppRouteEntry,
    pageModifier: Modifier,
    includeChrome: Boolean,
    routeScrollState: ScrollState,
    routeLazyListState: LazyListState,
) {
    val ctx = chrome.ctx
    val visibleRoute = visibleEntry.route
    Column(modifier = pageModifier.fillMaxSize()) {
        if (includeChrome && shouldRenderStandaloneRouteHeader(visibleRoute)) {
            val scrolled by remember(routeScrollState, routeLazyListState) {
                derivedStateOf { routeScrolled(routeScrollState, routeLazyListState) }
            }
            ShellHeader(chrome, visibleRoute, scrolled)
        }
        val barSpace = rememberBottomBarSpace(chrome, visibleRoute, includeChrome)
        Box(Modifier.weight(1f).fillMaxWidth().then(barSpace?.let { Modifier.bottomBarPage(it) } ?: Modifier)) {
            val actions = routeFloatingActions(ctx, visibleRoute, chrome.window.compactHeight)
            val dockedKeypad = remember { DockedKeypad() }
            // A selection bar takes the add button's place, so no room is held for it then.
            val held = actions.sync || (actions.add && !ctx.selectingTransactions)
            val docked = floatingActionsDocked(held && !dockedKeypad.open)
            CompositionLocalProvider(
                LocalFloatingActionClearance provides if (held && !docked) FloatingActionClearance else 0.dp,
                LocalBottomBarSpace provides barSpace,
                LocalDockedKeypad provides dockedKeypad,
            ) {
                Box(Modifier.fillMaxSize().aboveDockedActions(docked)) { ShellScreen(ctx, visibleEntry) }
                RouteFloatingActions(ctx, visibleRoute, actions, routeScrollState, routeLazyListState)
            }
        }
        if (includeChrome && visibleRoute.isTab(ctx.state.interfaceMode) && !chrome.useRail) {
            BottomNavigation(visibleRoute, ctx.navigation.selectTab)
        }
    }
}

private fun routeScrolled(
    scrollState: ScrollState,
    listState: LazyListState,
): Boolean = scrollState.value > 0 || listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 0

/** Whether the floating bottom bar lies over this route's foot, rather than beside it on a rail or under a sheet. */
private fun ShellChromeState.barOverlaysRoute(
    route: AppRoute,
    includeChrome: Boolean,
): Boolean = !includeChrome && !useRail && route.showsBottomNavigation()

/**
 * Keeps the route clear of the system bars and keyboard at its foot. Under the floating bottom bar only the keyboard
 * counts, since the bar's own strip is left to the page; a sheet's routes keep the sheet's own handling.
 */
@Composable
private fun routeSystemInsets(
    chrome: ShellChromeState,
    route: AppRoute,
    includeChrome: Boolean,
    inSheet: Boolean,
): Modifier =
    when {
        inSheet || route.isFullScreen() -> Modifier
        chrome.barOverlaysRoute(route, includeChrome) -> Modifier.windowInsetsPadding(WindowInsets.ime)
        else -> Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom))
    }

@Composable
private fun rememberBottomBarSpace(
    chrome: ShellChromeState,
    route: AppRoute,
    includeChrome: Boolean,
): BottomBarSpace? {
    val clearance = LocalShellBarClearance.current
    val overlays = chrome.barOverlaysRoute(route, includeChrome)
    return remember(clearance, overlays) { clearance?.takeIf { overlays }?.let(::BottomBarSpace) }
}

private val ShellContext.selectingTransactions: Boolean
    get() = state.activitySelecting || budgetScoped.activitySelectionTotalMinor != null

/** Which floating buttons the route shows over its content. */
private data class FloatingActionsShown(
    val sync: Boolean,
    val add: Boolean,
) {
    val any: Boolean get() = sync || add
}

private fun routeFloatingActions(
    ctx: ShellContext,
    visibleRoute: AppRoute,
    compactHeight: Boolean,
): FloatingActionsShown {
    val state = ctx.state
    val mobileSession = ctx.mobileSession
    val pendingSyncOperation =
        mobileSession.pendingWrites.firstOrNull {
            it.operationId == state.selectedConflictOperationId &&
                it.budgetId !in mobileSession.replacedBudgets &&
                (it.status == QUEUED_STATUS || (it.status == SENDING_STATUS && mobileSession.isSyncing))
        }
    return FloatingActionsShown(
        sync = visibleRoute == AppRoute.UNCERTAIN_WRITE && pendingSyncOperation != null,
        add =
            !compactHeight && offersQuickAdd(state, visibleRoute),
    )
}

@Composable
private fun BoxScope.RouteFloatingActions(
    ctx: ShellContext,
    route: AppRoute,
    shown: FloatingActionsShown,
    routeScrollState: ScrollState,
    routeLazyListState: LazyListState,
) {
    val state = ctx.state
    val mobileSession = ctx.mobileSession
    if (shown.sync) {
        val syncActionCompact by
            remember(routeScrollState) {
                derivedStateOf { routeScrollState.value > 72 }
            }
        val syncActionEnabled =
            !mobileSession.isSyncing && mobileSession.isAuthenticated
        FloatingSyncAction(
            compact = syncActionCompact,
            syncing = mobileSession.isSyncing,
            enabled = syncActionEnabled,
            onClick = ctx.budgetActions::syncNow,
            modifier =
                Modifier
                    .align(Alignment.BottomEnd)
                    .padding(bottom = bottomBarOverlap())
                    .padding(end = TandemSpacing.large, bottom = TandemSpacing.large),
        )
    }
    if (shown.add) {
        val addCompact by
            remember(routeScrollState, routeLazyListState) {
                derivedStateOf { routeScrollState.value > 72 || routeLazyListState.firstVisibleItemIndex > 0 }
            }
        val addOverPageFoot by
            remember(routeLazyListState) {
                derivedStateOf { routeLazyListState.footUnderFloatingAction() }
            }
        val selecting = ctx.selectingTransactions
        AnimatedVisibility(
            visible =
                !hidesAddOverPageFoot(route, addOverPageFoot, floatingActionsDocked()) &&
                    !selecting &&
                    LocalDockedKeypad.current?.open != true,
            modifier =
                Modifier
                    .align(Alignment.BottomEnd)
                    .padding(bottom = bottomBarOverlap())
                    .padding(end = TandemSpacing.large, bottom = TandemSpacing.large),
            enter = tandemFloatingEnter(tandemReduceMotion),
            exit = tandemFloatingExit(tandemReduceMotion),
        ) {
            FloatingTransactionAction(
                compact = addCompact,
                enabled = !state.readOnlyMode,
                onClick = { ctx.navigation.newTransaction(null) },
                onBlocked = { ctx.mobileSession.refuseWriteInReadOnlyMode() },
            )
        }
    }
}
