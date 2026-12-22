package app.tandemforactual.ui.app.shell

import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.feature.auth.needsEncryptedBudgetUnlock

/** Whether [route] offers adding a transaction, floating over it or, in a short window, in its header. */
internal fun offersQuickAdd(
    state: AppState,
    route: AppRoute,
): Boolean = route in QUICK_ADD_TABS && state.selectedBudgetId.isNotBlank() && !needsEncryptedBudgetUnlock(state, route)

private val QUICK_ADD_TABS = setOf(AppRoute.HOME, AppRoute.ACTIVITY, AppRoute.ACCOUNTS)
