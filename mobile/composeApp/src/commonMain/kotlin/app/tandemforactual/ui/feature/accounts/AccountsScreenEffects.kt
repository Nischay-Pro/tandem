@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.accounts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import app.tandemforactual.ui.core.ADD_ACCOUNTS_ACTION
import app.tandemforactual.ui.core.LINKED_BANKS_ACCOUNTS_ACTION
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState

/** Loads linked bank accounts, handles actions requested from the app bar and drops a stale import account request. */
@Composable
internal fun AccountsScreenEffects(
    state: AppState,
    navigation: AppNavigation,
    mobileSession: TandemMobileSession,
    addAccountSheet: AddAccountSheetState,
) {
    LaunchedEffect(state.selectedBudgetId) {
        if (state.selectedBudgetId.isNotBlank()) {
            runCatching {
                mobileSession.banking.loadLinkedAccounts(
                    state.selectedBudgetId,
                    state.encryptedPassword.takeIf { it.isNotBlank() },
                )
            }
        }
    }
    ForgetStatementAccountChoice(state)
    LaunchedEffect(state.accountsRequestedAction) {
        when (state.accountsRequestedAction) {
            ADD_ACCOUNTS_ACTION -> addAccountSheet.open(mobileSession)
            LINKED_BANKS_ACCOUNTS_ACTION -> navigation.open(AppRoute.BANK_CONNECTIONS)
            else -> return@LaunchedEffect
        }
        state.accountsRequestedAction = null
    }
}
