package app.tandemforactual.ui.app

import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveAccountSummary
import app.tandemforactual.ui.core.state.TransactionItem

/** The page a list route pushes for its open item when only the list fits. */
internal fun AppRoute.listDetailPage(): AppRoute? =
    when (this) {
        AppRoute.ACCOUNTS -> AppRoute.ACCOUNT_DETAIL
        AppRoute.ACTIVITY -> AppRoute.TRANSACTION_DETAIL
        else -> null
    }

internal fun accountDetailKey(
    state: AppState,
    liveAccounts: List<LiveAccountSummary>,
): String? = state.selectedAccountId.takeIf { selected -> liveAccounts.any { it.id == selected } }

internal fun activityDetailKey(
    state: AppState,
    liveActivityTransactions: List<TransactionItem>,
): String? =
    state.selectedTransactionRecordId.takeIf { selected ->
        selected.isNotBlank() && liveActivityTransactions.any { it.recordId == selected }
    }
