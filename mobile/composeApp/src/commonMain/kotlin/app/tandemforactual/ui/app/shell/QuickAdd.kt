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

/**
 * Whether the add button steps aside while a page's last item shows but sits under it. Only the accounts page ends in
 * buttons it would cover; the others end in rows, and a short page that scrolls only by the button's clearance would
 * otherwise hide it at rest. A docked button has its own strip and covers nothing.
 */
internal fun hidesAddOverPageFoot(
    route: AppRoute,
    footUnderButton: Boolean,
    docked: Boolean = false,
): Boolean = footUnderButton && route == AppRoute.ACCOUNTS && !docked
