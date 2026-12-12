package app.tandemforactual.ui.feature.retirement

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import app.tandemforactual.data.planning.AccountMovement
import app.tandemforactual.data.planning.RetirementProfile
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppState

/** Whether the linked accounts' transactions are still loading, are in, or couldn't load. */
internal enum class HistoryLoad { LOADING, LOADED, FAILED }

/** The linked accounts' transactions, and each account's first transaction date with its starting balance. */
internal data class AccountHistory(
    val movements: Map<String, List<AccountMovement>>,
    val startDates: Map<String, String>,
    val load: HistoryLoad,
)

private val loading = AccountHistory(emptyMap(), emptyMap(), HistoryLoad.LOADING)

/** Loads [profiles]' linked accounts' history for the selected budget, again when the accounts change. */
@Composable
internal fun rememberAccountHistory(
    state: AppState,
    mobileSession: TandemMobileSession,
    profiles: List<RetirementProfile>,
): AccountHistory {
    var history by remember(state.selectedBudgetId) { mutableStateOf(loading) }
    val accountIds = profiles.flatMap { it.accountIds }.distinct()
    LaunchedEffect(state.selectedBudgetId, accountIds) {
        val password = state.encryptedPassword.takeIf { it.isNotBlank() }
        history = history.copy(load = HistoryLoad.LOADING)
        val movements = mobileSession.insights.tryLoadAccountMovements(state.selectedBudgetId, accountIds, password)
        val dates = movements?.let { mobileSession.insights.tryLoadAccountStartDates(state.selectedBudgetId, accountIds, password) }
        history =
            if (movements != null && dates != null) {
                AccountHistory(movements, dates, HistoryLoad.LOADED)
            } else {
                AccountHistory(movements.orEmpty(), emptyMap(), HistoryLoad.FAILED)
            }
    }
    return history
}
