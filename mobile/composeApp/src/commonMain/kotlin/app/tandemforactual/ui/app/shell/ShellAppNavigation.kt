package app.tandemforactual.ui.app.shell

import androidx.compose.runtime.withFrameNanos
import app.tandemforactual.ui.app.isReportDetail
import app.tandemforactual.ui.app.isTransactionForm
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppRouteEntry
import app.tandemforactual.ui.core.state.hasUnsavedTransactionDraft
import app.tandemforactual.ui.core.state.isSetupRoute
import app.tandemforactual.ui.core.state.unlinkReplacedEntry
import kotlinx.coroutines.launch

/** The [AppNavigation] handed to screens, backed by this navigator's back stack. [hasBudget] says if one is saved here. */
internal fun ShellNavigator.appNavigation(hasBudget: (String) -> Boolean = { false }): AppNavigation {
    val backStack = shell.backStack
    return AppNavigation(
        open = this::openRoute,
        openSchedule = { scheduleId ->
            if (beginRouteTransition()) {
                coroutineScope.launch {
                    withFrameNanos { }
                    state.pendingScheduleToOpenId = scheduleId
                    if (backStack.lastOrNull()?.route != AppRoute.SCHEDULES) {
                        shell.routeTransitionDirection = 1f
                        backStack.add(newRouteEntry(AppRoute.SCHEDULES))
                    }
                }
                true
            } else {
                false
            }
        },
        reset = { next ->
            state.pendingScheduleToOpenId = null
            shell.routeTransitionDirection = 0f
            shell.savedTabBackStacks = ""
            backStack.clear()
            backStack.add(newRouteEntry(next))
        },
        replaceTop = { next ->
            if (next != AppRoute.SCHEDULES) state.pendingScheduleToOpenId = null
            shell.routeTransitionDirection = 1f
            if (backStack.isNotEmpty()) backStack.removeAt(backStack.lastIndex)
            backStack.add(newRouteEntry(next))
        },
        newTransaction = this::newTransaction,
        selectTab = this::selectTab,
        back = this::handleBack,
        backToList = {
            if (backStack.lastOrNull()?.route?.isTransactionForm() == true && backStack.size > 2) {
                shell.transactionSheetPopCount = 2
                shell.transactionSheetClosing = true
            } else if (backStack.size > 2) {
                shell.routeTransitionDirection = -1f
                backStack.removeAt(backStack.lastIndex)
                backStack.removeAt(backStack.lastIndex)
            } else {
                handleBack()
            }
        },
        selectTabRoot = this::selectTabRoot,
        afterSignIn = { leaveSignIn(hasBudget) },
        hasUnsavedDraft = { state.hasUnsavedTransactionDraft(backStack.map { it.route }) },
        leaveReplacedEntry = ::leaveReplacedEntry,
    )
}

/** Left there, the replaced entry's review page would read as if the entry had been discarded. */
private fun ShellNavigator.leaveReplacedEntry() {
    val below = shell.backStack.indexOfLast { it.route.isTransactionForm() } - 1
    if (state.replacesOperationId.isNotEmpty() && shell.backStack.getOrNull(below)?.route == AppRoute.UNCERTAIN_WRITE) {
        shell.backStack.removeAt(below)
    }
}

/** Back to the page signing in was opened from when its budget is still here, otherwise on to choose one. */
private fun ShellNavigator.leaveSignIn(hasBudget: (String) -> Boolean) {
    val pages = shell.backStack.dropLastWhile { it.route.isSetupRoute() }
    if (pages.isNotEmpty() && state.hasCompletedSyncOnboarding && hasBudget(state.selectedBudgetId)) {
        shell.routeTransitionDirection = -1f
        repeat(shell.backStack.size - pages.size) { shell.backStack.removeAt(shell.backStack.lastIndex) }
    } else {
        appNavigation().reset(AppRoute.BUDGET_CHOOSER)
    }
}

/** An [AppNavigation] that keeps its identity across shell compositions and always acts through the [current] one. */
internal fun latestNavigation(current: () -> AppNavigation): AppNavigation =
    AppNavigation(
        open = { current().open(it) },
        openSchedule = { current().openSchedule(it) },
        reset = { current().reset(it) },
        replaceTop = { current().replaceTop(it) },
        newTransaction = { current().newTransaction(it) },
        selectTab = { current().selectTab(it) },
        back = { current().back() },
        backToList = { current().backToList() },
        selectTabRoot = { current().selectTabRoot(it) },
        afterSignIn = { current().afterSignIn() },
        hasUnsavedDraft = { current().hasUnsavedDraft() },
        leaveReplacedEntry = { current().leaveReplacedEntry() },
    )

private fun ShellNavigator.openRoute(next: AppRoute) {
    val backStack = shell.backStack
    if (next != AppRoute.SCHEDULES) state.pendingScheduleToOpenId = null
    if (beginRouteTransition()) {
        coroutineScope.launch {
            // Finish the opening pointer dispatch before swapping in interactive content.
            withFrameNanos { }
            if (next == AppRoute.NEW_TRANSACTION) {
                newTransaction(null)
            } else if (setupPageBelow(backStack, next)) {
                shell.routeTransitionDirection = -1f
                while (backStack.last().route != next) backStack.removeAt(backStack.lastIndex)
            } else if (backStack.lastOrNull()?.route != next) {
                // Editing a saved transaction must not show what a form left without a reset still marked.
                if (next == AppRoute.EDIT_TRANSACTION) state.unlinkReplacedEntry()
                if (next.isTransactionForm()) {
                    shell.transactionSheetClosing = false
                    shell.transactionSheetPopCount = 1
                }
                if (next.isReportDetail() && backStack.lastOrNull()?.route != AppRoute.REPORTS) {
                    selectTab(AppRoute.REPORTS)
                }
                shell.routeTransitionDirection = 1f
                backStack.add(newRouteEntry(next))
            }
        }
    }
}

/** Whether [next] is a sign-in step already open below the top, so opening it again goes back to it and the arrow leads out. */
internal fun setupPageBelow(
    backStack: List<AppRouteEntry>,
    next: AppRoute,
): Boolean = next in setOf(AppRoute.SERVER_ADDRESS, AppRoute.SIGN_IN) && backStack.dropLast(1).any { it.route == next }
