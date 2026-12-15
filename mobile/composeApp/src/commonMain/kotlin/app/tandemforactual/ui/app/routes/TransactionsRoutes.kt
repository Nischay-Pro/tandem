@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.app.routes

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import app.tandemforactual.ui.app.ScreenContext
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.feature.transactions.TransactionDetailScreen
import app.tandemforactual.ui.feature.transactions.TransactionFormScreen
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.account_kind_other
import app.tandemforactual.ui.generated.resources.accounts_uncategorized
import app.tandemforactual.ui.generated.resources.selector_recent
import org.jetbrains.compose.resources.stringResource

/** Screens for the transactions routes. */
internal val transactionsScreens: Map<AppRoute, @Composable (ScreenContext) -> Unit> =
    mapOf(
        AppRoute.TRANSACTION_DETAIL to
            @Composable { ctx ->
                with(ctx) {
                    TransactionDetailScreen(state, mobileSession, navigation, merchantIconMatcher)
                }
            },
        AppRoute.NEW_TRANSACTION to @Composable { ctx -> TransactionForm(ctx) },
        AppRoute.EDIT_TRANSACTION to @Composable { ctx -> TransactionForm(ctx) },
    )

@Composable
private fun TransactionForm(ctx: ScreenContext) {
    val labels =
        CategoryPickerLabels(
            uncategorized = stringResource(Res.string.accounts_uncategorized),
            recent = stringResource(Res.string.selector_recent),
            other = stringResource(Res.string.account_kind_other),
        )
    with(ctx) {
        TransactionFormScreen(
            route,
            isForegroundRoute,
            state,
            navigation,
            mobileSession,
            liveAccounts,
            onSaveTransaction,
            onDeleteTransaction,
            onCreateTransaction,
        ) {
            categoryPickerModel(
                state.selectedBudgetId.isNotBlank(),
                income = false,
                liveBudgetMonth,
                mobileSession.categoryRecords,
                mobileSession.categoryGroupRecords,
                liveTransactions,
                labels,
            )
        }
    }
}
