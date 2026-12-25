package app.tandemforactual.ui.app.shell

import app.tandemforactual.ui.app.QuickActionEvents
import app.tandemforactual.ui.app.dropAddTransaction
import app.tandemforactual.ui.core.state.isTab

/** Whether a waiting Add request can open the form now: a budget with an account to add to, on a tab, not locked or read-only. */
internal fun ShellContext.canOpenQuickAdd(): Boolean =
    state.selectedBudgetId.isNotBlank() &&
        !state.readOnlyMode &&
        route.isTab() &&
        !contentLocked &&
        shell.liveAccounts.any { !it.offBudget }

/** Says why a waiting Add request can't open while editing is locked, and drops it; false when nothing was refused. */
internal fun ShellContext.refuseQuickAddWhileReadOnly(): Boolean {
    if (!state.readOnlyMode || state.selectedBudgetId.isBlank() || contentLocked) return false
    mobileSession.refuseWriteInReadOnlyMode()
    QuickActionEvents.dropAddTransaction()
    return true
}
