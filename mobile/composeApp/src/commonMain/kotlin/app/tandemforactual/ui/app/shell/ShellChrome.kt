@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.app.shell

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import app.tandemforactual.data.store.isDemoBudgetId
import app.tandemforactual.ui.app.AppHeader
import app.tandemforactual.ui.app.windowControlsPadding
import app.tandemforactual.ui.core.CONFLICT_STATUS
import app.tandemforactual.ui.core.MILLIS_PER_HOUR
import app.tandemforactual.ui.core.MILLIS_PER_MINUTE
import app.tandemforactual.ui.core.MILLIS_PER_SECOND
import app.tandemforactual.ui.core.format.MomentFormatTemplates
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.asUiText
import app.tandemforactual.ui.core.format.formatMomentAtEpochMilliseconds
import app.tandemforactual.ui.core.format.numberSeparators
import app.tandemforactual.ui.core.format.resolve
import app.tandemforactual.ui.core.format.syncMomentFormatTemplates
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.keyboard.TypingState
import app.tandemforactual.ui.core.platform.DeviceConnectivity
import app.tandemforactual.ui.core.platform.ShakeListener
import app.tandemforactual.ui.core.security.hidesContentInAppSwitcher
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.UnsentRead
import app.tandemforactual.ui.core.session.budget.budgetMutationsWaitingForConnection
import app.tandemforactual.ui.core.session.budget.pendingBudgetMutationCount
import app.tandemforactual.ui.core.session.reviewEditCount
import app.tandemforactual.ui.core.session.shouldShowBudgetCreateAction
import app.tandemforactual.ui.core.session.shownStatus
import app.tandemforactual.ui.core.session.unsentRead
import app.tandemforactual.ui.core.session.waitingEditCount
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.InterfaceMode
import app.tandemforactual.ui.core.state.MainCloudStatus
import app.tandemforactual.ui.core.state.headerSyncCaption
import app.tandemforactual.ui.core.state.isTab
import app.tandemforactual.ui.core.state.resolveMainCloudStatus
import app.tandemforactual.ui.core.ui.LocalMaskNames
import app.tandemforactual.ui.core.ui.twoFingerDoubleTap
import app.tandemforactual.ui.design.feedback.LocalNoticeClearance
import app.tandemforactual.ui.design.feedback.NoticeClearance
import app.tandemforactual.ui.design.feedback.NoticeEdge
import app.tandemforactual.ui.design.feedback.reservesNoticeSpace
import app.tandemforactual.ui.design.templates.LocalSearchPageHost
import app.tandemforactual.ui.design.templates.SearchPageHost
import app.tandemforactual.ui.design.theme.LocalTabletopFold
import app.tandemforactual.ui.design.theme.TandemBackHandler
import app.tandemforactual.ui.design.theme.TandemSystemBars
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.design.theme.WindowSizeInfo
import app.tandemforactual.ui.design.theme.currentWindowSizeInfo
import app.tandemforactual.ui.design.theme.isDarkTheme
import app.tandemforactual.ui.design.theme.keyboardCrampsPage
import app.tandemforactual.ui.design.theme.tandemSystemBarsDarkOverride
import app.tandemforactual.ui.feature.sync.conflictPayeeTitle
import app.tandemforactual.ui.feature.sync.conflictPrivacy
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.shell_sample_caption
import app.tandemforactual.ui.generated.resources.sync_status_offline_title
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource

private const val HEADER_CLOCK_TICK_MS = MILLIS_PER_MINUTE
private const val SYNC_ALIGNED_CLOCK_WINDOW_MS = MILLIS_PER_HOUR
private const val MIN_HEADER_CLOCK_DELAY_MS = MILLIS_PER_SECOND

/** Window and sync status values the shell chrome shares within one composition. */
internal class ShellChromeState(
    val ctx: ShellContext,
    val window: WindowSizeInfo,
    val mainCloudStatus: MainCloudStatus,
    private val headerClockMs: State<Long>,
) {
    val useRail get() = window.usesRail

    /** The sample budget never syncs, so it shows [sampleCaption] instead of a sync status. */
    fun syncCaption(
        sampleCaption: String,
        templates: MomentFormatTemplates = MomentFormatTemplates.ENGLISH,
    ): UiText? =
        when {
            isDemoBudgetId(ctx.state.selectedBudgetId) -> {
                sampleCaption.asUiText()
            }

            mainCloudStatus == MainCloudStatus.OFFLINE -> {
                uiText(Res.string.sync_status_offline_title)
            }

            else -> {
                headerSyncCaption(
                    mainCloudStatus,
                    ctx.mobileSession.waitingEditCount(ctx.state.selectedBudgetId),
                    ctx.mobileSession.reviewEditCount(ctx.state.selectedBudgetId),
                    ctx.mobileSession.localSyncState?.lastSyncedAtEpochMs,
                    headerClockMs.value,
                    separators = ctx.mobileSession.budgetDisplaySettings.numberSeparators(),
                    formatMoment = { moment, now -> formatMomentAtEpochMilliseconds(moment, now, templates) },
                )
            }
        }
}

/** Everything inside the theme: system bars, back handling, the scaffold and the overlays above it. */
@Composable
internal fun ShellFrame(
    ctx: ShellContext,
    isAppInForeground: Boolean,
) {
    val state = ctx.state
    val window = currentWindowSizeInfo()
    val isDark = isDarkTheme(state.theme, isSystemInDarkTheme())
    val hideInAppSwitcher = hidesContentInAppSwitcher(state.biometricLockEnabled, state.privacyModeEnabled, state.selectedBudgetEncrypted)
    SideEffect {
        ctx.env.onSystemAppearanceChanged?.invoke(isDark, state.theme == ThemeMode.SYSTEM)
        ctx.env.onAppSwitcherPrivacyChanged?.invoke(hideInAppSwitcher)
    }
    TandemSystemBars(tandemSystemBarsDarkOverride ?: isDark)
    TandemBackHandler(
        enabled = backStaysInApp(ctx.backStack, ctx.transactionSheetActive, state),
        onBack = ctx.navigator::handleCurrentRouteBack,
        onBackProgress = ctx.navigator::updateBackGesture,
    )
    val headerClockMs = rememberHeaderClock(ctx, isAppInForeground)
    val deviceOnline by DeviceConnectivity.online.collectAsState()
    val cloudStatus = rememberSettledCloudStatus(mainCloudStatus(state, ctx.mobileSession, deviceOnline == false))
    val chrome = ShellChromeState(ctx, window, cloudStatus, headerClockMs)
    val tabletopFold by ctx.env.tabletopFold.collectAsState()
    val noticeClearance = remember { NoticeClearance() }
    val typing = remember { TypingState() }
    val hidesHeader = remember { mutableStateOf(false) }
    val showsBack = headerShowsBack(ctx.routeEntry.route, ctx.backStack.size, state.interfaceMode)
    val currentBack by rememberUpdatedState(ctx.navigator::handleCurrentRouteBack)
    val searchHost = remember(hidesHeader, showsBack) { SearchPageHost(hidesHeader, if (showsBack) ({ currentBack() }) else null) }
    CompositionLocalProvider(
        LocalSearchPageHost provides searchHost,
        LocalTabletopFold provides tabletopFold,
        LocalNoticeClearance provides noticeClearance,
        LocalMaskNames provides (state.privacyModeEnabled && state.privacyMaskNames),
    ) {
        typing.TrackTyping {
            val toggleAmounts = { state.privacyModeEnabled = !state.privacyModeEnabled }
            ShakeListener(state.hideAmountsShake && isAppInForeground, toggleAmounts)
            val editorOpen = ctx.transactionSheetActive && !ctx.contentLocked
            ShellPages(chrome, typing, editorOpen, Modifier.twoFingerDoubleTap(state.hideAmountsGesture, toggleAmounts))
            if (editorOpen) TransactionTaskSheet(chrome)
            ShellOverlays(chrome, isAppInForeground)
        }
    }
}

@Composable
internal fun rememberHeaderClock(
    ctx: ShellContext,
    isAppInForeground: Boolean,
): State<Long> {
    val headerClockMs = remember { mutableStateOf(ctx.env.nowEpochMillis()) }
    val lastSyncedAtEpochMs = ctx.mobileSession.localSyncState?.lastSyncedAtEpochMs
    LaunchedEffect(isAppInForeground, lastSyncedAtEpochMs) {
        if (!isAppInForeground) return@LaunchedEffect
        headerClockMs.value = ctx.env.nowEpochMillis()
        while (true) {
            delay(headerClockDelayMs(ctx.env.nowEpochMillis(), lastSyncedAtEpochMs))
            headerClockMs.value = ctx.env.nowEpochMillis()
        }
    }
    return headerClockMs
}

internal fun headerClockDelayMs(
    nowEpochMs: Long,
    lastSyncedAtEpochMs: Long?,
): Long {
    val sinceSync = lastSyncedAtEpochMs?.let { nowEpochMs - it }
    val phase =
        if (sinceSync != null && sinceSync in 0L until SYNC_ALIGNED_CLOCK_WINDOW_MS) {
            sinceSync % HEADER_CLOCK_TICK_MS
        } else {
            nowEpochMs.mod(HEADER_CLOCK_TICK_MS)
        }
    return (HEADER_CLOCK_TICK_MS - phase).coerceAtLeast(MIN_HEADER_CLOCK_DELAY_MS)
}

internal fun mainCloudStatus(
    state: AppState,
    mobileSession: TandemMobileSession,
    deviceOffline: Boolean,
): MainCloudStatus {
    val resolved =
        resolveMainCloudStatus(
            syncEnabled =
                state.selectedBudgetId.isNotBlank() &&
                    !isDemoBudgetId(state.selectedBudgetId) &&
                    (mobileSession.isAuthenticated || mobileSession.isRestoringStoredSession),
            isSyncing = mobileSession.isSyncing,
            hasSyncError = mobileSession.syncError != null,
            persistedSyncStatus = mobileSession.localSyncState?.status,
            pendingWriteStatuses = mobileSession.pendingWrites.map { it.shownStatus },
            hasSuccessfulSync = mobileSession.localSyncState?.lastSyncedAtEpochMs != null,
            hasPendingBudgetChanges =
                mobileSession.budgetQueue.pendingBudgetMutationCount(state.selectedBudgetId) > 0 ||
                    (mobileSession.unsentInCopy[state.selectedBudgetId] ?: 0) > 0,
            budgetChangesWaitingForConnection = mobileSession.budgetQueue.budgetMutationsWaitingForConnection(state.selectedBudgetId),
        )
    val status = resolved.savedOnlyHereWhen(state.selectedBudgetId in mobileSession.replacedBudgets)
    return status.onceAllRead(mobileSession, state.selectedBudgetId).offlineWhen(deviceOffline)
}

/** Until the queue and the copy have been read, nothing says they hold nothing unsent. */
private fun MainCloudStatus.onceAllRead(
    mobileSession: TandemMobileSession,
    budgetId: String,
): MainCloudStatus {
    if (this != MainCloudStatus.SYNCED) return this
    return when (mobileSession.unsentRead(budgetId)) {
        UnsentRead.DONE -> this
        UnsentRead.FAILED -> MainCloudStatus.SAVED_HERE
        UnsentRead.UNDER_WAY -> MainCloudStatus.SYNCING
    }
}

/** Switch budget can be the only page, with nothing behind it for a back button to lead to. */
internal fun headerShowsBack(
    route: AppRoute,
    pages: Int,
    mode: InterfaceMode,
): Boolean = !route.isTab(mode) && (pages > 1 || route != AppRoute.SWITCH_BUDGET)

/** Whether a short window's header adds transactions from [route], in place of the button that floats over it in taller ones. */
private fun ShellContext.headerOffersAdd(route: AppRoute): Boolean =
    when {
        transactionSheetActive -> false
        route == AppRoute.BUDGET -> shouldShowBudgetCreateAction(state.selectedBudgetId.isNotBlank(), budgetScoped.budgetGroupReorderActive)
        else -> offersQuickAdd(state, route) && !state.activitySelecting && budgetScoped.activitySelectionTotalMinor == null
    }

/** The app header for [headerRoute], with the sync status, budget switcher and short-window add action. */
@Composable
internal fun ShellHeader(
    chrome: ShellChromeState,
    headerRoute: AppRoute,
    scrolled: Boolean = false,
) {
    if (headerRoute == AppRoute.WELCOME || headerRoute == AppRoute.STARTUP) return
    if (LocalSearchPageHost.current?.hidesHeader?.value == true && keyboardCrampsPage()) return
    val ctx = chrome.ctx
    val state = ctx.state
    val mobileSession = ctx.mobileSession
    val navigation = ctx.navigation
    val conflictOperation =
        if (headerRoute == AppRoute.CONFLICT_REVIEW) {
            mobileSession.pendingWrites
                .firstOrNull { it.operationId == state.selectedConflictOperationId && it.status == CONFLICT_STATUS }
        } else {
            null
        }
    val conflictTitle =
        conflictPayeeTitle(conflictOperation, ctx.shell.liveTransactions, mobileSession)?.let(state.conflictPrivacy::name)
    Box(Modifier.scrolledHeaderSurface(scrolled, hairline = true).windowControlsPadding().reservesNoticeSpace(NoticeEdge.TOP)) {
        AppHeader(
            route = headerRoute,
            state = state,
            showBack = headerShowsBack(headerRoute, ctx.backStack.size, state.interfaceMode),
            onBack = ctx.navigator::handleCurrentRouteBack,
            onSync = { navigation.open(AppRoute.SYNC_CENTER) },
            syncStatus = chrome.mainCloudStatus,
            pendingWriteStatuses = mobileSession.pendingWrites.map { it.shownStatus },
            onBudget = { navigation.open(AppRoute.SWITCH_BUDGET) },
            onOpenRoute = navigation.open,
            actualConnected = mobileSession.isServerReachable,
            liveAccounts = ctx.shell.liveAccounts,
            liveBudgetMonth = ctx.shell.liveBudgetMonth,
            activitySelectionTotalMinor = ctx.budgetScoped.activitySelectionTotalMinor,
            conflictTitle = conflictTitle,
            compactHeight = chrome.window.compactHeight,
            onAddTransaction =
                if (chrome.window.compactHeight && ctx.headerOffersAdd(headerRoute)) ({ navigation.newTransaction(null) }) else null,
            addTransactionEnabled = !state.readOnlyMode,
            onAddBlocked = { mobileSession.refuseWriteInReadOnlyMode() },
            syncCaption = chrome.syncCaption(stringResource(Res.string.shell_sample_caption), syncMomentFormatTemplates())?.resolve(),
            onRefreshBudgets =
                ctx.signInActions::refreshBudgets.takeIf { mobileSession.isAuthenticated && mobileSession.isServerReachable },
            refreshingBudgets = mobileSession.isLoadingBudgets,
            onOpenMenu = if (!chrome.useRail && state.selectedBudgetId.isNotBlank()) ({ state.menuOpen = true }) else null,
        )
    }
}
