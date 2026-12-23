package app.tandemforactual.ui.app.shell

import app.tandemforactual.ui.app.shiftBudgetMonth
import app.tandemforactual.ui.app.showBudgetMonth
import app.tandemforactual.ui.core.format.currentMonthId
import app.tandemforactual.ui.core.keyboard.Shortcut
import app.tandemforactual.ui.core.keyboard.ShortcutAction
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.BudgetSheetRequest
import app.tandemforactual.ui.core.state.MoveMoneyRequest
import app.tandemforactual.ui.core.state.isTrackingBudget

private val MONTH_ROUTES = setOf(AppRoute.BUDGET, AppRoute.CATEGORY_GROUP, AppRoute.CATEGORY_DETAIL)

/** Rows that change the budget wait out read-only mode; some also need an envelope budget or an open category. */
internal fun ShellContext.canRunShortcut(shortcut: Shortcut): Boolean =
    shortcutRunnable(shortcut.action, state.readOnlyMode, state.isTrackingBudget, route)

internal fun shortcutRunnable(
    action: ShortcutAction,
    readOnly: Boolean,
    tracking: Boolean,
    route: AppRoute,
): Boolean {
    val editable = !readOnly
    val envelope = editable && !tracking
    return when (action) {
        ShortcutAction.NEW_TRANSACTION, ShortcutAction.SCAN_RECEIPT -> editable
        ShortcutAction.IMPORT_STATEMENT, ShortcutAction.COPY_LAST_MONTH -> editable
        ShortcutAction.AUTO_ASSIGN, ShortcutAction.HOLD -> envelope
        ShortcutAction.MOVE_MONEY -> envelope && route == AppRoute.CATEGORY_DETAIL
        else -> true
    }
}

/** The menu bar rows past the basic shell ones: budget commands, month changes and more screens to open. */
internal fun ShellContext.runMenuCommand(shortcut: Shortcut): Boolean {
    if (!canRunShortcut(shortcut)) return false
    when (shortcut.action) {
        ShortcutAction.SWITCH_BUDGET -> openOnce(AppRoute.SWITCH_BUDGET)
        ShortcutAction.IMPORT_STATEMENT -> shell.statementPickRequested = true
        ShortcutAction.SCAN_RECEIPT -> scanReceipt()
        ShortcutAction.MOVE_MONEY -> state.categoryMoveMoneyRequest = MoveMoneyRequest(0L)
        ShortcutAction.PREVIOUS_MONTH, ShortcutAction.NEXT_MONTH, ShortcutAction.THIS_MONTH -> showMonth { changeMonth(shortcut.action) }
        ShortcutAction.AUTO_ASSIGN -> openBudgetSheet(BudgetSheetRequest.AUTO_ASSIGN)
        ShortcutAction.COPY_LAST_MONTH -> openBudgetSheet(BudgetSheetRequest.COPY_LAST_MONTH)
        ShortcutAction.HOLD -> openBudgetSheet(BudgetSheetRequest.HOLD)
        ShortcutAction.OPEN -> openOnce(shortcut.route ?: return false)
        else -> return false
    }
    return true
}

private fun ShellContext.openOnce(target: AppRoute) {
    if (route != target) navigation.open(target)
}

private fun ShellContext.scanReceipt() = navigation.scanIntoAddForm(state, route)

/** Asks for a receipt scan in the add form on screen, or opens one. */
internal fun AppNavigation.scanIntoAddForm(
    state: AppState,
    route: AppRoute,
) {
    state.receiptScanRequested = true
    if (route != AppRoute.NEW_TRANSACTION) newTransaction(null)
}

private fun ShellContext.showMonth(change: () -> Unit) {
    change()
    if (route !in MONTH_ROUTES) navigation.selectTab(AppRoute.BUDGET)
}

private fun ShellContext.changeMonth(action: ShortcutAction) {
    when (action) {
        ShortcutAction.PREVIOUS_MONTH -> state.shiftBudgetMonth(-1)
        ShortcutAction.NEXT_MONTH -> state.shiftBudgetMonth(1)
        else -> state.showBudgetMonth(currentMonthId())
    }
}

internal fun ShellContext.openBudgetSheet(request: BudgetSheetRequest) {
    state.menuOpen = false
    state.budgetSheetRequest = request
    if (route != AppRoute.BUDGET) navigation.selectTabRoot(AppRoute.BUDGET)
}
