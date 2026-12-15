@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.app.shell

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.withFrameNanos
import app.tandemforactual.data.store.AppPreferencesStore
import app.tandemforactual.data.store.bankSyncFailureAlert
import app.tandemforactual.data.store.clearReadOnlyNotices
import app.tandemforactual.data.store.forBudget
import app.tandemforactual.data.store.isDemoBudgetId
import app.tandemforactual.data.store.uncategorizedAlert
import app.tandemforactual.ui.app.QuickAction
import app.tandemforactual.ui.app.QuickActionEvents
import app.tandemforactual.ui.app.consumeBillScheduleId
import app.tandemforactual.ui.app.consumeMoveMoneyDraft
import app.tandemforactual.ui.app.consumeQuickAddDraft
import app.tandemforactual.ui.app.consumeRequestedAccount
import app.tandemforactual.ui.app.consumeSharedReceiptPhoto
import app.tandemforactual.ui.app.consumeSharedStatement
import app.tandemforactual.ui.app.consumeSharedText
import app.tandemforactual.ui.app.isBackPreviewStale
import app.tandemforactual.ui.app.isTransactionForm
import app.tandemforactual.ui.app.navigationRoutes
import app.tandemforactual.ui.core.format.BUILT_IN_PAYMENT_FORMATS
import app.tandemforactual.ui.core.format.customPaymentFormats
import app.tandemforactual.ui.core.format.platformMinuteOfDay
import app.tandemforactual.ui.core.format.platformTodayIsoDate
import app.tandemforactual.ui.core.format.readSharedTransactionText
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.actualUnsupported
import app.tandemforactual.ui.core.session.budget.processQueuedBudgetReorders
import app.tandemforactual.ui.core.session.finishAddingServer
import app.tandemforactual.ui.core.session.restoreConnectedServerHeaders
import app.tandemforactual.ui.core.session.scheduleOpenIdProofExpiry
import app.tandemforactual.ui.core.session.setReadOnlyMode
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.MoveMoneyRequest
import app.tandemforactual.ui.core.state.formatCurrency
import app.tandemforactual.ui.core.state.isTab
import app.tandemforactual.ui.core.state.loadMerchantIconCatalog
import app.tandemforactual.ui.core.state.loadMerchantIconMatcherPack
import app.tandemforactual.ui.design.theme.TandemMotion
import app.tandemforactual.ui.feature.onboarding.abandonedServerAddressFix
import app.tandemforactual.ui.feature.onboarding.changeServerAddress
import app.tandemforactual.ui.feature.transactions.receipt.fillFromSharedText
import app.tandemforactual.ui.feature.transactions.receipt.fillNewTransaction
import app.tandemforactual.ui.feature.transactions.receipt.parseSharedOrder
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.shell_icon_sources_load_failed
import app.tandemforactual.ui.generated.resources.shell_merchant_icons_load_failed
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.getString

/** Replays queued budget and schedule work for a new session and posts bank sync failure alerts. */
@Composable
internal fun SessionQueueEffects(
    env: ShellEnvironment,
    state: AppState,
    mobileSession: TandemMobileSession,
    appPreferencesStore: AppPreferencesStore?,
) {
    LaunchedEffect(mobileSession) {
        if (mobileSession.boundEncryptedBudgetId == null && state.selectedBudgetEncrypted) state.encryptedPassword = ""
        mobileSession.budgetQueue.processQueuedBudgetReorders()
    }
    LaunchedEffect(mobileSession) {
        mobileSession.schedules.processQueuedScheduleActions()
    }
    LaunchedEffect(mobileSession) {
        mobileSession.scheduleOpenIdProofExpiry()
    }
    SideEffect {
        mobileSession.setReadOnlyMode(state.lockEditing, isDemoBudgetId(state.selectedBudgetId), state.actualUnsupported)
    }
    LaunchedEffect(state.readOnlyMode, appPreferencesStore) {
        if (state.readOnlyMode) return@LaunchedEffect
        runCatching { appPreferencesStore?.clearReadOnlyNotices() }
        mobileSession.schedules.retryQueuedScheduleActions()
    }
    val serverVersions = mobileSession.serverVersions
    LaunchedEffect(serverVersions) {
        if (serverVersions?.actual != null) state.actualUnsupported = actualUnsupported(serverVersions)
    }
    LocalAlertEffects(env, state, mobileSession, appPreferencesStore)
}

@Composable
private fun LocalAlertEffects(
    env: ShellEnvironment,
    state: AppState,
    mobileSession: TandemMobileSession,
    appPreferencesStore: AppPreferencesStore?,
) {
    val bankLinks = mobileSession.banking.linkedAccountsForBudget(state.selectedBudgetId)
    LaunchedEffect(state.selectedBudgetId, bankLinks) {
        val links = bankLinks.takeIf { it.isNotEmpty() } ?: return@LaunchedEffect
        val store = appPreferencesStore ?: return@LaunchedEffect
        val post = env.postLocalAlert ?: return@LaunchedEffect
        val failing = links.filter { it.failure != null }.map { it.name }
        val policy = state.notificationPolicy
        bankSyncFailureAlert(store, state.selectedBudgetId, failing, policy, platformMinuteOfDay())?.let {
            post(policy.forBudget(it, state.selectedBudgetEncrypted))
        }
    }
    LaunchedEffect(mobileSession.transactionRecords) {
        val repository = mobileSession.repository ?: return@LaunchedEffect
        val store = appPreferencesStore ?: return@LaunchedEffect
        val post = env.postLocalAlert ?: return@LaunchedEffect
        if (state.selectedBudgetId.isBlank() || mobileSession.transactionRecords.isEmpty()) return@LaunchedEffect
        val policy = state.notificationPolicy
        uncategorizedAlert(repository, store, state.selectedBudgetId, platformTodayIsoDate(), policy, platformMinuteOfDay()) {
            state.formatCurrency(it)
        }?.let { post(policy.forBudget(it, state.selectedBudgetEncrypted)) }
    }
}

/** Runs deferred back presses and opens the screens that quick actions and shortcuts ask for. */
@Composable
internal fun NavigationEffects(ctx: ShellContext) {
    val state = ctx.state
    val shell = ctx.shell
    val mobileSession = ctx.mobileSession
    val route = ctx.route
    LaunchedEffect(shell.routeTransitionInputBlocked, shell.backButtonTransitionRunning, shell.pendingBackAfterRouteTransition) {
        if (!shell.routeTransitionInputBlocked && !shell.backButtonTransitionRunning && shell.pendingBackAfterRouteTransition) {
            shell.pendingBackAfterRouteTransition = false
            ctx.navigator.handleBack()
        }
    }
    SideEffect { mobileSession.feedback.setBudgetActionRoute(ctx.routeEntry) }
    LaunchedEffect(route) {
        if (!route.isTransactionForm()) state.receiptScanRequested = false
    }
    LaunchedEffect(route, mobileSession.isAuthenticated, mobileSession.openIdLoginProofState.addsServer) {
        val connected = mobileSession.apiClient.currentServerUrl.takeIf { mobileSession.isAuthenticated }
        abandonedServerAddressFix(route, state.serverUrl, connected)?.let { changeServerAddress(state, it) }
        if (route != AppRoute.SERVER_ADDRESS && route != AppRoute.SIGN_IN) {
            mobileSession.finishAddingServer()
            mobileSession.restoreConnectedServerHeaders()
        }
    }
    LaunchedEffect(mobileSession.budgets, state.selectedBudgetId) {
        mobileSession.budgets
            .firstOrNull { it.budgetId == state.selectedBudgetId }
            ?.name
            ?.takeIf { it.isNotBlank() && it != state.selectedBudget }
            ?.let { state.selectedBudget = it }
    }
    QuickAddEffect(ctx)
    QuickDestinationEffect(ctx)
}

@Composable
private fun QuickAddEffect(ctx: ShellContext) {
    val state = ctx.state
    val shell = ctx.shell
    val mobileSession = ctx.mobileSession
    val route = ctx.route
    val quickAddRequested by QuickActionEvents.addTransactionRequested.collectAsState()
    LaunchedEffect(
        quickAddRequested,
        route,
        state.selectedBudgetId,
        state.readOnlyMode,
        shell.liveAccounts.isEmpty(),
        ctx.contentLocked,
    ) {
        val budgetReady =
            state.selectedBudgetId.isNotBlank() &&
                !state.readOnlyMode &&
                route.isTab() &&
                !ctx.contentLocked &&
                shell.liveAccounts.any { !it.offBudget }
        if (!quickAddRequested || !budgetReady) return@LaunchedEffect
        delay(TandemMotion.ROUTE_MILLIS * 2L)
        if (!shell.routeTransitionInputBlocked && QuickActionEvents.consumeAddTransaction()) {
            if (QuickActionEvents.consumeReceiptScan()) state.receiptScanRequested = true
            QuickActionEvents.consumeSharedReceiptPhoto()?.let { state.pendingReceiptPhoto = it }
            ctx.navigator.newTransaction(QuickActionEvents.consumeRequestedAccount())
            QuickActionEvents.consumeSharedText()?.let { fillFromShared(ctx, it) }
            QuickActionEvents.consumeQuickAddDraft()?.let { draft ->
                val fractionDigits = state.budgetDisplaySettings?.currencyFractionDigits ?: 2
                fillNewTransaction(state, mobileSession, draft.amountMinor(fractionDigits), draft.payee)
            }
        }
    }
}

/** An order confirmation or e-receipt goes to the form to read with its items; anything else is read as a payment message. */
private suspend fun fillFromShared(
    ctx: ShellContext,
    text: String,
) {
    val state = ctx.state
    val mobileSession = ctx.mobileSession
    if (parseSharedOrder(text, platformTodayIsoDate()) != null) {
        state.pendingOrderText = text
        return
    }
    val formats = customPaymentFormats(mobileSession.planning.paymentFormats) + BUILT_IN_PAYMENT_FORMATS
    val shared = readSharedTransactionText(text, formats) ?: return
    val accounts =
        ctx.shell.liveAccounts
            .filterNot { it.closed }
            .map { it.id to it.name }
    fillFromSharedText(state, mobileSession, shared, accounts)
}

@Composable
private fun QuickDestinationEffect(ctx: ShellContext) {
    val state = ctx.state
    val route = ctx.route
    val quickDestination by QuickActionEvents.destinationRequested.collectAsState()
    LaunchedEffect(quickDestination, route, state.selectedBudgetId, ctx.contentLocked) {
        val budgetReady = state.selectedBudgetId.isNotBlank() && route.isTab() && !ctx.contentLocked
        if (quickDestination == null || !budgetReady) return@LaunchedEffect
        delay(TandemMotion.ROUTE_MILLIS * 2L)
        if (ctx.shell.routeTransitionInputBlocked) return@LaunchedEffect
        val target = quickDestinationRoute(QuickActionEvents.consumeDestination(), state) ?: return@LaunchedEffect
        state.menuOpen = false
        if (target == AppRoute.ACCOUNTS) QuickActionEvents.consumeSharedStatement()?.let(state::offerStatementFile)
        if (target in navigationRoutes(state.interfaceMode)) ctx.navigation.selectTab(target) else ctx.navigation.open(target)
    }
}

private fun quickDestinationRoute(
    action: QuickAction?,
    state: AppState,
): AppRoute? =
    when (action) {
        QuickAction.BUDGET_CHECKUP -> AppRoute.DATA_HEALTH
        QuickAction.ACCOUNTS -> AppRoute.ACCOUNTS
        QuickAction.REVIEW_TRANSACTIONS -> AppRoute.REVIEW_TRANSACTIONS
        QuickAction.MOVE_MONEY -> moveMoneyTarget(state)
        QuickAction.BILL -> billTarget(state)
        QuickAction.SUBSCRIPTIONS -> AppRoute.SUBSCRIPTIONS
        QuickAction.READ_ONLY -> AppRoute.SECURITY_PRIVACY
        QuickAction.RECEIPT_PHOTOS -> AppRoute.RECEIPT_PHOTOS
        else -> null
    }

/** Opens Schedules with the bill a widget row named, ready to post or skip. */
internal fun billTarget(state: AppState): AppRoute {
    QuickActionEvents.consumeBillScheduleId()?.let { state.pendingScheduleToOpenId = it }
    return AppRoute.SCHEDULES
}

/** Opens the category a move-money link names with the move sheet ready, or the budget when it names none. */
internal fun moveMoneyTarget(state: AppState): AppRoute {
    val draft = QuickActionEvents.consumeMoveMoneyDraft() ?: return AppRoute.BUDGET
    val categoryId = draft.fromId ?: draft.toId ?: return AppRoute.BUDGET
    val fractionDigits = state.budgetDisplaySettings?.currencyFractionDigits ?: 2
    state.selectedCategoryId = categoryId
    state.categoryMoveMoneyRequest = MoveMoneyRequest(0L, draft.fromId, draft.toId, draft.amountMinor(fractionDigits))
    return AppRoute.CATEGORY_DETAIL
}

/** Loads merchant icons on demand and settles the back preview once a route change lands. */
@Composable
internal fun RouteEntryEffects(ctx: ShellContext) {
    val shell = ctx.shell
    val mobileSession = ctx.mobileSession
    val routeEntry = ctx.routeEntry
    val route = ctx.route
    MerchantIconEffects(shell, mobileSession, route)
    LaunchedEffect(routeEntry) {
        if (route != AppRoute.STARTUP) ctx.env.onStartupComplete?.invoke()
        if (shell.skipNextRouteTransition) {
            shell.skipNextRouteTransition = false
            shell.backGestureCommitPending = false
            if (shell.backPreviewRoute == routeEntry) {
                // Keep the interactive preview in place until AnimatedContent has
                // promoted this same route entry to its foreground destination.
                ctx.coroutineScope.launch {
                    withFrameNanos { }
                    if (shell.backPreviewRoute == routeEntry) {
                        shell.backGestureProgress = 0f
                        shell.backGestureOutgoingEntry = null
                        shell.backPreviewRoute = null
                    }
                }
            } else {
                shell.backGestureProgress = 0f
                shell.backGestureOutgoingEntry = null
                shell.backPreviewRoute = null
            }
        }
    }
    LaunchedEffect(routeEntry) {
        if (isBackPreviewStale(shell.backPreviewRoute, shell.backGestureOutgoingEntry, routeEntry)) {
            shell.backGestureCancelJob?.cancel()
            shell.backGestureCancelJob = null
            shell.backGestureCommitPending = false
            shell.backButtonTransitionRunning = false
            shell.backGestureProgress = 0f
            shell.backGestureOutgoingEntry = null
            shell.backPreviewRoute = null
        }
    }
}

@Composable
private fun MerchantIconEffects(
    shell: AppShellState,
    mobileSession: TandemMobileSession,
    route: AppRoute,
) {
    val merchantMatcherNeeded = mobileSession.transactionRecords.isNotEmpty() || mobileSession.accountRecords.isNotEmpty()
    LaunchedEffect(mobileSession, merchantMatcherNeeded) {
        if (shell.merchantIconMatcher == null && shell.merchantIconMatcherLoadError == null && merchantMatcherNeeded) {
            try {
                shell.merchantIconMatcher = withContext(Dispatchers.Default) { loadMerchantIconMatcherPack() }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                shell.merchantIconMatcherLoadError = getString(Res.string.shell_merchant_icons_load_failed)
            }
        }
    }
    val merchantCatalogNeeded = route == AppRoute.MERCHANT_ICON_LICENSES
    LaunchedEffect(mobileSession, merchantCatalogNeeded) {
        if (shell.merchantIconCatalog == null && shell.merchantIconCatalogLoadError == null && merchantCatalogNeeded) {
            try {
                shell.merchantIconCatalog = withContext(Dispatchers.Default) { loadMerchantIconCatalog() }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                shell.merchantIconCatalogLoadError = getString(Res.string.shell_icon_sources_load_failed)
            }
        }
    }
}
