package app.tandemforactual.ui.app.shell

import app.tandemforactual.ui.app.ListDetailChange
import app.tandemforactual.ui.app.accountDetailKey
import app.tandemforactual.ui.app.activityDetailKey
import app.tandemforactual.ui.app.isTransactionForm
import app.tandemforactual.ui.app.listDetailPage
import app.tandemforactual.ui.app.navigationRoutes
import app.tandemforactual.ui.core.SPENDING
import app.tandemforactual.ui.core.format.platformTodayIsoDate
import app.tandemforactual.ui.core.navigation.openGeneralActivitySearch
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppRouteEntry
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.BackRequestDisposition
import app.tandemforactual.ui.core.state.TabReselectAction
import app.tandemforactual.ui.core.state.backRequestDisposition
import app.tandemforactual.ui.core.state.defaultNewTransactionAccount
import app.tandemforactual.ui.core.state.formatAmount
import app.tandemforactual.ui.core.state.requestedNewTransactionAccount
import app.tandemforactual.ui.core.state.restorePendingBudgetSelectionOrigin
import app.tandemforactual.ui.core.state.restoreTransactionDetailUnderForm
import app.tandemforactual.ui.core.state.routeContentStateKey
import app.tandemforactual.ui.core.state.routeHasUnsavedChanges
import app.tandemforactual.ui.core.state.selectAppTabNavigation
import app.tandemforactual.ui.core.state.selectAppTabRootNavigation
import app.tandemforactual.ui.core.state.startPage
import app.tandemforactual.ui.core.state.tabReselectAction
import app.tandemforactual.ui.core.state.transactionFormHasUnsavedChanges
import app.tandemforactual.ui.design.theme.TandemMotion
import app.tandemforactual.ui.feature.onboarding.hasOwnBudget
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val ROUTE_INPUT_SETTLE_MILLIS = 80L

/** Back stack operations of the app shell; rebuilt on every composition like the lambdas it replaces. */
internal class ShellNavigator(
    val shell: AppShellState,
    val state: AppState,
    val coroutineScope: CoroutineScope,
    val reduceMotion: Boolean,
) {
    private val backStack get() = shell.backStack

    fun newRouteEntry(nextRoute: AppRoute): AppRouteEntry {
        val entryId = shell.nextRouteEntryId
        shell.nextRouteEntryId += 1
        return AppRouteEntry(nextRoute, entryId)
    }

    fun beginRouteTransition(): Boolean =
        if (shell.routeTransitionInputBlocked) {
            false
        } else {
            shell.routeTransitionInputBlocked = true
            shell.routeTransitionInputJob?.cancel()
            shell.routeTransitionInputJob =
                coroutineScope.launch {
                    delay(TandemMotion.ROUTE_MILLIS.toLong() + ROUTE_INPUT_SETTLE_MILLIS)
                    shell.routeTransitionInputBlocked = false
                    shell.routeTransitionInputJob = null
                }
            true
        }

    fun newTransaction(requestedAccountId: String?) {
        if (!state.readOnlyMode && state.selectedBudgetId.isNotBlank()) {
            shell.transactionSheetClosing = false
            shell.transactionSheetPopCount = 1
            val overDetails = backStack.lastOrNull()?.route == AppRoute.TRANSACTION_DETAIL
            val defaultAccount =
                defaultNewTransactionAccount(
                    shell.liveAccounts,
                    requestedNewTransactionAccount(requestedAccountId, backStack.lastOrNull()?.route, state.selectedAccountId),
                    state.lastTransactionAccountId,
                    state.defaultTransactionAccountId.ifBlank { null },
                )
            state.transactionAmount = state.formatAmount(0)
            state.transactionAccount = defaultAccount?.name.orEmpty()
            state.newTransactionAccountId = defaultAccount?.id.orEmpty()
            state.newTransactionInitialAccountId = state.newTransactionAccountId
            state.newTransactionInitialAccountName = state.transactionAccount
            state.transactionPayee = ""
            state.newTransactionPayeeId = ""
            state.transactionCategory = ""
            state.newTransactionCategoryId = ""
            state.transactionDate = platformTodayIsoDate()
            state.newTransactionInitialDate = state.transactionDate
            state.transactionType = SPENDING
            state.transactionNotes = ""
            state.transactionSplit = null
            // Details underneath keep their transaction, and get it back when the form closes.
            if (!overDetails) state.clearSelectedTransaction()
            backStack.add(newRouteEntry(AppRoute.NEW_TRANSACTION))
        }
    }

    fun popRoute() {
        if (backStack.size > 1) {
            shell.routeTransitionDirection = -1f
            backStack.removeAt(backStack.lastIndex)
        }
    }

    fun selectTab(selectedTab: AppRoute) {
        state.pendingScheduleToOpenId = null
        if (backStack.lastOrNull()?.route == selectedTab) {
            reselectTab(selectedTab)
            return
        }
        val tabSelection = selectAppTabNavigation(backStack.toList(), shell.savedTabBackStacks, selectedTab, ::newRouteEntry)
        if (tabSelection.backStack != backStack.toList()) {
            shell.routeTransitionDirection = 0f
            backStack.clear()
            backStack.addAll(tabSelection.backStack)
        }
        shell.savedTabBackStacks = tabSelection.savedTabBackStacks
    }

    /** A tap on a workspace rail tab: the open tab goes to its top as in [selectTab], any other opens at its root. */
    fun tapTabRoot(selectedTab: AppRoute) {
        if (backStack.lastOrNull()?.route == selectedTab) {
            state.pendingScheduleToOpenId = null
            reselectTab(selectedTab)
        } else {
            selectTabRoot(selectedTab)
        }
    }

    fun selectTabRoot(selectedTab: AppRoute) {
        state.pendingScheduleToOpenId = null
        val tabSelection = selectAppTabRootNavigation(backStack.toList(), shell.savedTabBackStacks, selectedTab, ::newRouteEntry)
        if (tabSelection.backStack != backStack.toList()) {
            shell.routeTransitionDirection = 0f
            backStack.clear()
            backStack.addAll(tabSelection.backStack)
        }
        shell.savedTabBackStacks = tabSelection.savedTabBackStacks
    }

    fun performBack() {
        when (backRequestDisposition(shell.routeTransitionInputBlocked, shell.backButtonTransitionRunning)) {
            BackRequestDisposition.QUEUE_AFTER_BACK_TRANSITION -> {
                shell.queuedBackPresses += 1
            }

            BackRequestDisposition.DEFER_UNTIL_ROUTE_TRANSITION_FINISHES -> {
                shell.pendingBackAfterRouteTransition = true
            }

            BackRequestDisposition.START -> {
                if (beginRouteTransition()) startBack()
            }
        }
    }

    fun handleBack() {
        val currentRoute = backStack.lastOrNull()?.route
        if (currentRoute == AppRoute.SCHEDULES) state.pendingScheduleToOpenId = null
        if (transactionFormHasUnsavedChanges(state, currentRoute)) {
            cancelBackGesture()
            shell.showDiscardTransactionDialog = true
        } else if (routeHasUnsavedChanges(state, currentRoute)) {
            cancelBackGesture()
            shell.showDiscardChangesDialog = true
        } else if (backStack.any { it.route.isTransactionForm() }) {
            val formIndex = backStack.indexOfLast { it.route.isTransactionForm() }
            if (backStack.lastIndex > formIndex) {
                popPage()
            } else {
                if (currentRoute == AppRoute.NEW_TRANSACTION) restoreTransactionDetailUnderForm(state)
                shell.transactionSheetClosing = true
            }
        } else {
            val returningToUnlock = backStack.getOrNull(backStack.lastIndex - 1)?.route == AppRoute.BUDGET_UNLOCK
            if ((currentRoute == AppRoute.FIRST_SYNC && !returningToUnlock) || currentRoute == AppRoute.BUDGET_UNLOCK) {
                state.restorePendingBudgetSelectionOrigin()
            }
            performBack()
        }
    }

    fun handleCurrentRouteBack() {
        val payeesOverTransactionSheet =
            backStack.lastOrNull()?.route == AppRoute.MANAGE_PAYEES &&
                (
                    backStack.size == 1 ||
                        backStack[backStack.lastIndex - 1].route.let { it == AppRoute.CHOOSE_PAYEE || it.isTransactionForm() }
                )
        if (payeesOverTransactionSheet) {
            shell.routeTransitionInputJob?.cancel()
            shell.routeTransitionInputJob = null
            shell.routeTransitionInputBlocked = false
            shell.pendingBackAfterRouteTransition = false
            if (backStack.size > 1) {
                popPage()
            } else {
                shell.routeTransitionDirection = -1f
                backStack[backStack.lastIndex] = newRouteEntry(AppRoute.CHOOSE_PAYEE)
            }
        } else {
            handleBack()
        }
    }

    /** Pops the top page with the route motion, or lands at once where a back gesture already dragged it away. */
    private fun popPage() {
        if (beginRouteTransition()) {
            if (shell.backGestureCommitPending) shell.skipNextRouteTransition = true
            shell.routeTransitionDirection = -1f
            backStack.removeAt(backStack.lastIndex)
        } else {
            shell.pendingBackAfterRouteTransition = true
        }
    }
}

internal fun ShellNavigator.listDetailOpen(list: AppRoute): Boolean =
    when (list) {
        AppRoute.ACCOUNTS -> accountDetailKey(state, shell.liveAccounts) != null
        AppRoute.ACTIVITY -> activityDetailKey(state, shell.activityWindowTransactions) != null
        else -> false
    }

internal fun ShellNavigator.showListDetail(change: ListDetailChange) {
    shell.routeTransitionDirection = 0f
    when (change) {
        ListDetailChange.SHOW_PANE -> {
            shell.backStack.removeAt(shell.backStack.lastIndex)
        }

        ListDetailChange.SHOW_PAGE -> {
            shell.backStack
                .last()
                .route
                .listDetailPage()
                ?.let { shell.backStack.add(newRouteEntry(it)) }
        }
    }
}

private fun ShellNavigator.reselectTab(tab: AppRoute) {
    val key = routeContentStateKey(shell.backStack.last(), state.selectedBudgetId)
    val scroll = shell.routeScrollStates[key]
    val list = shell.routeLazyListStates[key]
    val atTop =
        (scroll?.value ?: 0) == 0 &&
            (list?.firstVisibleItemIndex ?: 0) == 0 &&
            (list?.firstVisibleItemScrollOffset ?: 0) == 0
    when (tabReselectAction(tab, atTop)) {
        TabReselectAction.SCROLL_TO_TOP -> {
            coroutineScope.launch {
                if (reduceMotion) {
                    scroll?.scrollTo(0)
                    list?.scrollToItem(0)
                } else {
                    launch { scroll?.animateScrollTo(0) }
                    list?.animateScrollToItem(0)
                }
            }
        }

        TabReselectAction.OPEN_ACTIVITY_SEARCH -> {
            openGeneralActivitySearch(state, appNavigation())
        }

        TabReselectAction.SHOW_ACCOUNT_SEARCH -> {
            state.accountsSearchExpanded = true
        }

        TabReselectAction.NONE -> {}
    }
}

/**
 * The page Back leads to from a lone setup page: sign-in from the budget list, the address from first-time sign-in, and
 * from the first sync of a budget that is already here, the start page.
 */
internal fun loneSetupBack(
    backStack: List<AppRouteEntry>,
    state: AppState,
): AppRoute? =
    when {
        backStack.size != 1 -> null

        backStack.last().route == AppRoute.BUDGET_CHOOSER -> AppRoute.SIGN_IN

        backStack.last().route == AppRoute.SIGN_IN && !hasOwnBudget(state) -> AppRoute.SERVER_ADDRESS

        backStack.last().route == AppRoute.FIRST_SYNC &&
            hasOwnBudget(
                state,
            )
        -> startPage(state.startPageName, navigationRoutes(state.interfaceMode))

        else -> null
    }

/** Whether Back stays in the app: from any page that has one before it, and from a lone setup page that has a step to go back to. */
internal fun backStaysInApp(
    backStack: List<AppRouteEntry>,
    transactionSheetActive: Boolean,
    state: AppState,
): Boolean = (backStack.size > 1 || loneSetupBack(backStack, state) != null) && !transactionSheetActive

private fun ShellNavigator.startBack() {
    val setupStep = loneSetupBack(shell.backStack, state)
    if (setupStep != null) {
        if (shell.backStack.last().route == AppRoute.FIRST_SYNC) state.connectionsAsked = true
        if (shell.backGestureCommitPending || shell.backGestureCancelJob != null) {
            shell.backGestureCancelJob?.cancel()
            shell.backGestureCancelJob = null
            shell.backGestureCommitPending = false
            shell.backGestureProgress = 1f
            shell.skipNextRouteTransition = true
        } else {
            cancelBackGesture()
        }
        shell.routeTransitionDirection = -1f
        shell.backStack[shell.backStack.lastIndex] = newRouteEntry(setupStep)
        return
    }
    val backAnimationWasRunning = shell.backGestureCancelJob != null
    shell.backGestureCancelJob?.cancel()
    shell.backGestureCancelJob = null
    if (shell.backGestureCommitPending || backAnimationWasRunning) {
        shell.backGestureCommitPending = false
        shell.backGestureProgress = 1f
        shell.skipNextRouteTransition = true
        popRoute()
    } else if (shell.backStack.size > 1) {
        // Button back runs the same route pair and progress transform as predictive back.
        startBackButtonTransition()
    }
}

private fun ShellNavigator.cancelBackGesture() {
    shell.backGestureCancelJob?.cancel()
    shell.backGestureCancelJob = null
    shell.backGestureCommitPending = false
    shell.backButtonTransitionRunning = false
    shell.backGestureProgress = 0f
    shell.backGestureOutgoingEntry = null
    shell.backPreviewRoute = null
    shell.queuedBackPresses = 0
}

private fun AppState.clearSelectedTransaction() {
    selectedTransactionRecordId = ""
    selectedTransactionAccountId = ""
    selectedTransactionPayeeId = ""
    selectedTransactionCategoryId = ""
    selectedTransactionDate = ""
    selectedTransactionAmountMinor = null
    selectedTransactionIsLive = false
    selectedTransactionIsTransfer = false
}
